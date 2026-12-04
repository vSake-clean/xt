package pl.vsake.gadacz;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import pl.vsake.gadacz.audio.AudioEngine;
import pl.vsake.gadacz.audio.Spatial;
import pl.vsake.gadacz.net.Crypto;
import pl.vsake.gadacz.net.Peer;
import pl.vsake.gadacz.net.PeerManager;

/**
 * Logika czatu głosowego: zbliżeniowy (przestrzenny), grupy, rozmowy prywatne,
 * nie przeszkadzać, wyciszanie i głośności. Nie zależy od Minecrafta (patrz {@link Game}).
 */
public final class Voice implements PeerManager.Host, AudioEngine.Sink, AudioEngine.Gains {
	public static final byte P_AUDIO = 16;
	public static final byte P_STATE = 17;
	public static final byte P_CALL_INVITE = 18;
	public static final byte P_CALL_ACCEPT = 19;
	public static final byte P_CALL_DECLINE = 20;
	public static final byte P_CALL_HANGUP = 21;

	public static final byte KIND_PROXIMITY = 0;
	public static final byte KIND_GROUP = 1;
	public static final byte KIND_PRIVATE = 2;

	public static final byte FLAG_WHISPER = 1;
	public static final byte FLAG_SHOUT = 2;

	private static final byte DECLINE_NO = 0;
	private static final byte DECLINE_BUSY = 1;
	private static final byte DECLINE_DND = 2;

	public enum Sound { JOIN, LEAVE, RING, CONNECT, HANGUP }

	/** To, czego logika potrzebuje od gry. Wszystkie metody muszą być bezpieczne wątkowo. */
	public interface Game {
		UUID selfId();

		String selfName();

		Set<UUID> onlinePlayers();

		String nameOf(UUID id);

		boolean proveIdentity(String serverId);

		boolean verifyIdentity(String name, UUID id, String serverId);

		/** Pozycja oczu gracza [x,y,z] albo null, gdy go nie widać (daleko / inny wymiar). */
		double[] position(UUID id);

		/** Słuchacz (kamera): [x, y, z, yaw]. */
		double[] listener();

		void message(String text);

		void inviteMessage(String fromName);

		void sound(Sound s);
	}

	private final Game game;
	private final Config config;
	private PeerManager net;
	private AudioEngine audio;

	/** Zegar (podmieniany w testach). */
	java.util.function.LongSupplier clock = System::currentTimeMillis;
	/** Przez tyle ms od startu rozmowy nie wierzymy starym pakietom stanu, które mogły dojść wolniejszą drogą. */
	static final long CALL_GRACE_MS = 5_000;
	private volatile long callStartedAt;

	// Ustawiane z wątku gry co tick
	public volatile byte micFlags;

	// Stan
	private final java.util.concurrent.atomic.AtomicLong stateVersion = new java.util.concurrent.atomic.AtomicLong(System.currentTimeMillis());
	private volatile byte[] groupId;
	private volatile String groupName = "";
	private volatile UUID callPartner;
	private volatile UUID incomingInvite;
	private volatile long incomingInviteAt;
	private volatile UUID outgoingInvite;
	private volatile long outgoingInviteAt;

	public Voice(Game game, Config config) {
		this.game = game;
		this.config = config;
	}

	public void attach(PeerManager net, AudioEngine audio) {
		this.net = net;
		this.audio = audio;
	}

	public PeerManager net() {
		return net;
	}

	public AudioEngine audio() {
		return audio;
	}

	// ------------------------------------------------------------------ PeerManager.Host

	@Override
	public UUID selfId() {
		return game.selfId();
	}

	@Override
	public String selfName() {
		return game.selfName();
	}

	@Override
	public Set<UUID> onlinePlayers() {
		return game.onlinePlayers();
	}

	@Override
	public String nameOf(UUID id) {
		return game.nameOf(id);
	}

	@Override
	public boolean proveIdentity(String serverId) {
		return game.proveIdentity(serverId);
	}

	@Override
	public boolean verifyIdentity(String name, UUID id, String serverId) {
		return game.verifyIdentity(name, id, serverId);
	}

	@Override
	public void onPeerAdded(Peer p) {
		net.send(p, P_STATE, stateBytes(), true);
	}

	@Override
	public void onPeerRemoved(Peer p) {
		if (audio != null) audio.forget(p.uuid);
		if (p.uuid.equals(callPartner)) {
			callPartner = null;
			broadcastState();
			game.message(p.name + " rozłączył się – koniec rozmowy.");
			game.sound(Sound.HANGUP);
		}
		if (inMyGroup(p)) {
			game.message(p.name + " opuścił grupę.");
			game.sound(Sound.LEAVE);
		}
		if (p.uuid.equals(incomingInvite)) incomingInvite = null;
		if (p.uuid.equals(outgoingInvite)) outgoingInvite = null;
	}

	@Override
	public void onPeerChanged(Peer p) {
		// stan połączenia jest czytany bezpośrednio przez interfejs
	}

	@Override
	public void onPacket(Peer p, byte type, ByteBuffer body) {
		switch (type) {
			case P_AUDIO -> onAudio(p, body);
			case P_STATE -> onState(p, body);
			case P_CALL_INVITE -> onInvite(p);
			case P_CALL_ACCEPT -> onAccept(p);
			case P_CALL_DECLINE -> onDecline(p, body.hasRemaining() ? body.get() : DECLINE_NO);
			case P_CALL_HANGUP -> onHangup(p);
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ głos: wysyłanie

	@Override
	public void onEncoded(byte[] opus, int seq) {
		PeerManager n = net;
		if (n == null) return;
		byte flags = micFlags;
		UUID partner = callPartner;
		if (partner != null) {
			Peer p = n.peer(partner);
			if (p != null) n.send(p, P_AUDIO, audioBytes(KIND_PRIVATE, flags, seq, opus), false);
			return;
		}
		byte[] g = groupId;
		if (g != null) {
			byte[] pkt = audioBytes(KIND_GROUP, flags, seq, opus);
			for (Peer p : n.peers()) {
				if (Arrays.equals(g, p.groupId)) n.send(p, P_AUDIO, pkt, false);
			}
			return;
		}
		double[] me = game.position(game.selfId());
		if (me == null) return;
		double range = rangeFor(flags) + 4;
		byte[] pkt = audioBytes(KIND_PROXIMITY, flags, seq, opus);
		for (Peer p : n.peers()) {
			double[] pos = game.position(p.uuid);
			if (pos == null) continue;
			double dx = pos[0] - me[0], dy = pos[1] - me[1], dz = pos[2] - me[2];
			if (dx * dx + dy * dy + dz * dz <= range * range) n.send(p, P_AUDIO, pkt, false);
		}
	}

	private static byte[] audioBytes(byte kind, byte flags, int seq, byte[] opus) {
		return ByteBuffer.allocate(6 + opus.length).put(kind).put(flags).putInt(seq).put(opus).array();
	}

	public double rangeFor(byte flags) {
		if ((flags & FLAG_SHOUT) != 0) return config.shoutRange;
		if ((flags & FLAG_WHISPER) != 0) return config.whisperRange;
		return config.normalRange;
	}

	// ------------------------------------------------------------------ głos: odbieranie

	private void onAudio(Peer p, ByteBuffer b) {
		if (b.remaining() < 7 || audio == null) return;
		byte kind = b.get();
		byte flags = b.get();
		int seq = b.getInt();
		byte[] opus = new byte[b.remaining()];
		b.get(opus);
		if (config.isMuted(p.uuid)) return;
		if (kind == KIND_PRIVATE && !p.uuid.equals(callPartner)) return;
		if (kind == KIND_GROUP && !inMyGroup(p)) return;
		audio.receive(p.uuid, kind, flags, seq, opus);
	}

	@Override
	public boolean gain(UUID who, byte kind, byte flags, float[] lr) {
		if (config.isMuted(who)) return false;
		float v = config.volumeOf(who);
		switch (kind) {
			case KIND_PRIVATE -> {
				if (!who.equals(callPartner)) return false;
				lr[0] = lr[1] = v * config.privateVolume;
				return true;
			}
			case KIND_GROUP -> {
				lr[0] = lr[1] = v * config.groupVolume;
				return true;
			}
			default -> {
				double[] pos = game.position(who);
				double[] lis = game.listener();
				if (pos == null || lis == null) return false;
				if (!Spatial.proximity(pos[0] - lis[0], pos[1] - lis[1], pos[2] - lis[2], (float) lis[3], rangeFor(flags), lr)) return false;
				float k = v * config.proximityVolume;
				lr[0] *= k;
				lr[1] *= k;
				return true;
			}
		}
	}

	// ------------------------------------------------------------------ stan (grupa, rozmowa, DND)

	private byte[] stateBytes() {
		try {
			ByteArrayOutputStream bo = new ByteArrayOutputStream();
			DataOutputStream o = new DataOutputStream(bo);
			o.writeLong(stateVersion.incrementAndGet());
			byte[] g = groupId;
			o.writeBoolean(g != null);
			if (g != null) {
				o.write(g);
				o.writeUTF(groupName);
			}
			o.writeBoolean(config.doNotDisturb);
			UUID c = callPartner;
			o.writeBoolean(c != null);
			if (c != null) {
				o.writeLong(c.getMostSignificantBits());
				o.writeLong(c.getLeastSignificantBits());
			}
			return bo.toByteArray();
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	public void broadcastState() {
		if (net != null) net.broadcast(P_STATE, stateBytes());
	}

	private void onState(Peer p, ByteBuffer b) {
		boolean wasInGroup = inMyGroup(p);
		try {
			long version = b.getLong();
			synchronized (p) {
				// stan mógł przyjść dwiema drogami w złej kolejności – starszy ignorujemy
				if (version <= p.stateVersion) return;
				p.stateVersion = version;
			}
			byte[] g = null;
			String name = "";
			if (b.get() != 0) {
				g = new byte[8];
				b.get(g);
				int len = b.getShort() & 0xFFFF;
				if (len > b.remaining()) return;
				byte[] s = new byte[len + 2];
				s[0] = (byte) (len >> 8);
				s[1] = (byte) len;
				b.get(s, 2, len);
				try {
					name = new java.io.DataInputStream(new java.io.ByteArrayInputStream(s)).readUTF();
				} catch (IOException e) {
					return;
				}
			}
			boolean dnd = b.get() != 0;
			UUID call = b.get() != 0 ? new UUID(b.getLong(), b.getLong()) : null;
			p.groupId = g;
			p.groupName = name;
			p.dnd = dnd;
			p.callPartner = call;
		} catch (RuntimeException e) {
			return;
		}
		boolean nowInGroup = inMyGroup(p);
		if (!wasInGroup && nowInGroup) {
			game.message(p.name + " dołączył do grupy.");
			game.sound(Sound.JOIN);
		} else if (wasInGroup && !nowInGroup) {
			game.message(p.name + " opuścił grupę.");
			game.sound(Sound.LEAVE);
		}
		if (p.uuid.equals(callPartner) && !game.selfId().equals(p.callPartner) && clock.getAsLong() - callStartedAt > CALL_GRACE_MS) {
			// druga strona już nie jest z nami w rozmowie (zgubione „rozłącz”)
			endCall(p.name + " zakończył rozmowę.");
		}
	}

	public boolean inMyGroup(Peer p) {
		byte[] g = groupId;
		return g != null && Arrays.equals(g, p.groupId);
	}

	public static byte[] groupIdFor(String name, String password) {
		return Arrays.copyOf(Crypto.sha256(("gadacz-grupa\0" + name.toLowerCase() + "\0" + password).getBytes(StandardCharsets.UTF_8)), 8);
	}

	// ------------------------------------------------------------------ komendy gracza

	public void joinGroup(String name, String password, boolean created) {
		if (callPartner != null) hangupAndEnd("Zakończono rozmowę prywatną.");
		groupId = groupIdFor(name, password == null ? "" : password);
		groupName = name;
		broadcastState();
		int others = groupMembers().size();
		game.message((created ? "Utworzono grupę " : "Dołączono do grupy ") + name
				+ (password == null || password.isEmpty() ? "" : " (z hasłem)")
				+ (others > 0 ? ". W grupie: " + others + " graczy." : ". Na razie jesteś sam – inni wpisują to samo."));
		game.sound(Sound.JOIN);
	}

	public void leaveGroup() {
		if (groupId == null) {
			game.message("Nie jesteś w żadnej grupie.");
			return;
		}
		groupId = null;
		groupName = "";
		broadcastState();
		game.message("Opuszczono grupę.");
		game.sound(Sound.LEAVE);
	}

	public List<Peer> groupMembers() {
		List<Peer> out = new ArrayList<>();
		PeerManager n = net;
		if (n == null) return out;
		for (Peer p : n.peers()) if (inMyGroup(p)) out.add(p);
		return out;
	}

	public Peer findPeer(String name) {
		PeerManager n = net;
		if (n == null) return null;
		for (Peer p : n.peers()) if (p.name.equalsIgnoreCase(name)) return p;
		return null;
	}

	public void call(String name) {
		Peer p = findPeer(name);
		if (p == null) {
			game.message(name + " nie ma moda Gadacz albo jeszcze się nie połączył.");
			return;
		}
		if (p.uuid.equals(callPartner)) {
			game.message("Już rozmawiasz z " + p.name + ".");
			return;
		}
		if (p.dnd) {
			game.message(p.name + " ma włączone „nie przeszkadzać”.");
			return;
		}
		outgoingInvite = p.uuid;
		outgoingInviteAt = clock.getAsLong();
		net.send(p, P_CALL_INVITE, new byte[0], true);
		game.message("Dzwonię do " + p.name + "…");
		game.sound(Sound.RING);
	}

	public void accept() {
		UUID from = incomingInvite;
		Peer p = from == null ? null : net.peer(from);
		if (p == null) {
			game.message("Nikt teraz nie dzwoni.");
			return;
		}
		incomingInvite = null;
		callStartedAt = clock.getAsLong();
		callPartner = p.uuid;
		net.send(p, P_CALL_ACCEPT, new byte[0], true);
		broadcastState();
		game.message("Rozmowa prywatna z " + p.name + ". Słyszycie tylko siebie. /gadacz rozlacz kończy.");
		game.sound(Sound.CONNECT);
	}

	public void decline() {
		UUID from = incomingInvite;
		Peer p = from == null ? null : net.peer(from);
		incomingInvite = null;
		if (p == null) {
			game.message("Nikt teraz nie dzwoni.");
			return;
		}
		net.send(p, P_CALL_DECLINE, new byte[] {DECLINE_NO}, true);
		game.message("Odrzucono połączenie od " + p.name + ".");
	}

	public void hangup() {
		UUID partner = callPartner;
		if (partner == null) {
			UUID out = outgoingInvite;
			if (out != null) {
				outgoingInvite = null;
				Peer callee = net.peer(out);
				// druga osoba ma przestać dzwonić u siebie
				if (callee != null) net.send(callee, P_CALL_HANGUP, new byte[0], true);
				game.message("Anulowano dzwonienie.");
			} else {
				game.message("Nie jesteś w rozmowie.");
			}
			return;
		}
		hangupAndEnd("Rozmowa zakończona.");
	}

	/** Kończy rozmowę i mówi o tym drugiej stronie. */
	private void hangupAndEnd(String msg) {
		UUID partner = callPartner;
		Peer p = partner == null || net == null ? null : net.peer(partner);
		if (p != null) net.send(p, P_CALL_HANGUP, new byte[0], true);
		endCall(msg);
	}

	private void endCall(String msg) {
		if (callPartner == null) return;
		if (audio != null) audio.forget(callPartner);
		callPartner = null;
		broadcastState();
		game.message(msg);
		game.sound(Sound.HANGUP);
	}

	public void setDoNotDisturb(boolean on) {
		config.doNotDisturb = on;
		config.save();
		broadcastState();
		game.message(on ? "Nie przeszkadzać: WŁĄCZONE (nikt do Ciebie nie zadzwoni)." : "Nie przeszkadzać: wyłączone.");
	}

	private void onInvite(Peer p) {
		if (config.doNotDisturb) {
			net.send(p, P_CALL_DECLINE, new byte[] {DECLINE_DND}, true);
			return;
		}
		if (callPartner != null) {
			net.send(p, P_CALL_DECLINE, new byte[] {DECLINE_BUSY}, true);
			return;
		}
		if (p.uuid.equals(outgoingInvite)) {
			// obaj dzwonimy do siebie naraz – po prostu łączymy
			outgoingInvite = null;
			incomingInvite = p.uuid;
			accept();
			return;
		}
		incomingInvite = p.uuid;
		incomingInviteAt = clock.getAsLong();
		game.inviteMessage(p.name);
		game.sound(Sound.RING);
	}

	private void onAccept(Peer p) {
		if (!p.uuid.equals(outgoingInvite)) {
			// już nie dzwonimy (anulowane albo wygasło) – niech druga strona nie wisi w pół-rozmowie
			if (!p.uuid.equals(callPartner)) net.send(p, P_CALL_HANGUP, new byte[0], true);
			return;
		}
		outgoingInvite = null;
		callStartedAt = clock.getAsLong();
		callPartner = p.uuid;
		broadcastState();
		game.message(p.name + " odebrał. Rozmowa prywatna – słyszycie tylko siebie.");
		game.sound(Sound.CONNECT);
	}

	private void onDecline(Peer p, byte reason) {
		if (!p.uuid.equals(outgoingInvite)) return;
		outgoingInvite = null;
		game.message(switch (reason) {
			case DECLINE_BUSY -> p.name + " jest teraz w innej rozmowie.";
			case DECLINE_DND -> p.name + " ma włączone „nie przeszkadzać”.";
			default -> p.name + " odrzucił połączenie.";
		});
		game.sound(Sound.HANGUP);
	}

	private void onHangup(Peer p) {
		if (p.uuid.equals(callPartner)) endCall(p.name + " zakończył rozmowę.");
		else if (p.uuid.equals(incomingInvite)) incomingInvite = null;
	}

	/** Wołane co tick z wątku gry: wygasanie zaproszeń. */
	public void tick() {
		long now = clock.getAsLong();
		if (outgoingInvite != null && now - outgoingInviteAt > 30_000) {
			outgoingInvite = null;
			game.message("Nikt nie odebrał.");
		}
		if (incomingInvite != null && now - incomingInviteAt > 30_000) {
			incomingInvite = null;
		}
		UUID partner = callPartner;
		if (partner != null && now - callStartedAt > CALL_GRACE_MS && net != null) {
			// siatka bezpieczeństwa: druga strona od dawna twierdzi, że z nami nie rozmawia
			Peer p = net.peer(partner);
			if (p != null && !game.selfId().equals(p.callPartner)) endCall(p.name + " zakończył rozmowę.");
		}
	}

	// ------------------------------------------------------------------ do interfejsu

	public String groupName() {
		return groupId == null ? null : groupName;
	}

	public UUID callPartner() {
		return callPartner;
	}

	public UUID incomingInvite() {
		return incomingInvite;
	}

	public UUID outgoingInvite() {
		return outgoingInvite;
	}
}
