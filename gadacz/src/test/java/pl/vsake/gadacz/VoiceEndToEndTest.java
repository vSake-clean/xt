package pl.vsake.gadacz;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pl.vsake.gadacz.audio.AudioEngine;
import pl.vsake.gadacz.net.FakeBroker;
import pl.vsake.gadacz.net.Peer;
import pl.vsake.gadacz.net.PeerManager;

/** Dwóch (i trzech) wirtualnych graczy łączy się przez atrapę brokera, bez Minecrafta. */
class VoiceEndToEndTest {
	private FakeBroker broker;
	private final List<Player> players = new CopyOnWriteArrayList<>();

	@BeforeAll
	static void loopback() {
		System.setProperty("gadacz.loopback", "true");
	}

	@AfterEach
	void cleanup() throws Exception {
		for (Player p : players) p.close();
		if (broker != null) broker.close();
	}

	/** Wirtualny gracz: implementacja Voice.Game + prawdziwy PeerManager/Voice. */
	final class Player implements Voice.Game {
		final UUID id = UUID.randomUUID();
		final String name;
		final Config config = new Config();
		final Map<UUID, double[]> pos = new ConcurrentHashMap<>();
		volatile Set<UUID> online = Set.of();
		final List<String> messages = new CopyOnWriteArrayList<>();
		final List<Voice.Sound> sounds = new CopyOnWriteArrayList<>();
		final List<byte[]> received = new CopyOnWriteArrayList<>();
		final Map<UUID, String> names = new ConcurrentHashMap<>();
		final boolean canProve;
		Voice voice;
		PeerManager net;
		AudioEngine audio;

		Player(String name) {
			this.name = name;
			this.canProve = !name.startsWith("Offline");
			pos.put(id, new double[] {0, 64, 0});
		}

		void start(boolean direct) throws Exception {
			voice = new Voice(this, config);
			audio = new AudioEngine(voice, voice);
			net = new PeerManager(voice, new PeerManager.Options(
					List.of(new PeerManager.Broker("127.0.0.1", broker.port(), false)), List.of(), direct, 0));
			voice.attach(net, audio);
			net.start();
		}

		void close() {
			if (net != null) net.close();
		}

		@Override public UUID selfId() { return id; }
		@Override public String selfName() { return name; }
		@Override public Set<UUID> onlinePlayers() { return online; }
		@Override public String nameOf(UUID u) { return names.get(u); }
		@Override public boolean proveIdentity(String serverId) { return canProve; }
		@Override public boolean verifyIdentity(String n, UUID u, String serverId) {
			for (Player p : players) if (p.id.equals(u) && p.name.equals(n)) return p.canProve;
			return false;
		}
		@Override public double[] position(UUID u) { return pos.get(u); }
		@Override public double[] listener() { double[] p = pos.get(id); return new double[] {p[0], p[1], p[2], 0}; }
		@Override public void message(String text) { messages.add(text); }
		@Override public void inviteMessage(String fromName) { messages.add("INVITE " + fromName); }
		@Override public void sound(Voice.Sound s) { sounds.add(s); }
	}

	private Player[] world(boolean direct, String... names) throws Exception {
		broker = new FakeBroker();
		Player[] ps = new Player[names.length];
		for (int i = 0; i < names.length; i++) {
			ps[i] = new Player(names[i]);
			players.add(ps[i]);
		}
		Set<UUID> all = new java.util.HashSet<>();
		for (Player p : ps) all.add(p.id);
		for (Player p : ps) {
			p.online = Set.copyOf(all);
			for (Player q : ps) {
				p.names.put(q.id, q.name);
				p.pos.put(q.id, q.pos.get(q.id));
			}
		}
		for (Player p : ps) p.start(direct);
		return ps;
	}

	private static void await(String what, BooleanSupplier cond) throws InterruptedException {
		long until = System.currentTimeMillis() + 15_000;
		while (System.currentTimeMillis() < until) {
			if (cond.getAsBoolean()) return;
			Thread.sleep(50);
		}
		throw new AssertionError("Nie doczekano się: " + what);
	}

	private static void connected(Player a, Player b) throws InterruptedException {
		await(a.name + " widzi " + b.name, () -> a.net.peer(b.id) != null && b.net.peer(a.id) != null);
	}

	@Test
	void handshakeDirectLinkAndVerification() throws Exception {
		Player[] p = world(true, "Ala", "Bob");
		connected(p[0], p[1]);
		Peer bobAtAla = p[0].net.peer(p[1].id);
		assertEquals("Bob", bobAtAla.name);
		await("połączenie bezpośrednie", () -> p[0].net.peer(p[1].id).link() == Peer.Link.DIRECT
				&& p[1].net.peer(p[0].id).link() == Peer.Link.DIRECT);
		await("weryfikacja tożsamości", () -> Boolean.TRUE.equals(p[0].net.peer(p[1].id).verified)
				&& Boolean.TRUE.equals(p[1].net.peer(p[0].id).verified));
	}

	@Test
	void unverifiableAccountIsMarked() throws Exception {
		Player[] p = world(true, "Ala", "OfflineKrzys");
		connected(p[0], p[1]);
		await("oznaczenie jako niezweryfikowany", () -> Boolean.FALSE.equals(p[0].net.peer(p[1].id).verified));
		await("Krzyś weryfikuje Alę", () -> Boolean.TRUE.equals(p[1].net.peer(p[0].id).verified));
	}

	@Test
	void proximityAudioArrivesDirectAndRespectsRange() throws Exception {
		Player[] p = world(true, "Ala", "Bob");
		connected(p[0], p[1]);
		await("bezpośrednio", () -> p[1].net.peer(p[0].id).link() == Peer.Link.DIRECT);

		// blisko: Bob słyszy Alę
		p[0].voice.onEncoded(new byte[] {1, 2, 3, 4}, 1);
		await("dźwięk dotarł", () -> p[1].audio.isSpeaking(p[0].id));

		// daleko (100 bloków): Ala w ogóle nie wysyła
		double[] far = {100, 64, 0};
		p[0].pos.put(p[1].id, far);
		p[1].pos.put(p[1].id, far);
		p[1].audio.forget(p[0].id);
		p[0].voice.onEncoded(new byte[] {1, 2, 3, 4}, 2);
		Thread.sleep(400);
		assertFalse(p[1].audio.isSpeaking(p[0].id), "poza zasięgiem nie powinno być słychać");

		// ale krzyk ma zasięg 64, a szept tylko 8
		float[] lr = new float[2];
		p[1].pos.put(p[0].id, new double[] {40, 64, 0});
		p[1].pos.put(p[1].id, new double[] {0, 64, 0});
		assertFalse(p[1].voice.gain(p[0].id, Voice.KIND_PROXIMITY, (byte) 0, lr), "40 bloków: normalny głos nie sięga");
		assertTrue(p[1].voice.gain(p[0].id, Voice.KIND_PROXIMITY, Voice.FLAG_SHOUT, lr), "40 bloków: krzyk sięga");
		p[1].pos.put(p[0].id, new double[] {10, 64, 0});
		assertFalse(p[1].voice.gain(p[0].id, Voice.KIND_PROXIMITY, Voice.FLAG_WHISPER, lr), "10 bloków: szept nie sięga");
	}

	@Test
	void relayFallbackWhenNoDirectPath() throws Exception {
		Player[] p = world(false, "Ala", "Bob");
		connected(p[0], p[1]);
		int before = broker.published.get();
		p[0].voice.onEncoded(new byte[] {9, 9, 9}, 1);
		await("dźwięk przez przekaźnik", () -> p[1].audio.isSpeaking(p[0].id));
		assertTrue(broker.published.get() > before);
		assertEquals(Peer.Link.CONNECTING, p[1].net.peer(p[0].id).link());
	}

	@Test
	void privateCallOnlyPartnerHears() throws Exception {
		Player[] p = world(true, "Ala", "Bob", "Cyryl");
		connected(p[0], p[1]);
		connected(p[0], p[2]);
		connected(p[1], p[2]);

		p[0].voice.call("bob");
		await("zaproszenie", () -> p[1].voice.incomingInvite() != null);
		assertTrue(p[1].messages.contains("INVITE Ala"));
		p[1].voice.accept();
		await("rozmowa", () -> p[1].id.equals(p[0].voice.callPartner()) && p[0].id.equals(p[1].voice.callPartner()));

		p[0].voice.onEncoded(new byte[] {5, 5, 5}, 1);
		await("Bob słyszy", () -> p[1].audio.isSpeaking(p[0].id));
		Thread.sleep(300);
		assertFalse(p[2].audio.isSpeaking(p[0].id), "Cyryl stoi obok, ale nie słyszy rozmowy prywatnej");

		p[1].voice.hangup();
		await("koniec rozmowy u Ali", () -> p[0].voice.callPartner() == null);
		assertNull(p[1].voice.callPartner());
	}

	@Test
	void doNotDisturbDeclinesAutomatically() throws Exception {
		Player[] p = world(true, "Ala", "Bob");
		connected(p[0], p[1]);
		p[1].voice.setDoNotDisturb(true);
		await("stan DND dotarł", () -> p[0].net.peer(p[1].id).dnd);
		p[0].voice.call("Bob");
		assertTrue(p[0].messages.stream().anyMatch(m -> m.contains("nie przeszkadzać")));
		assertNull(p[1].voice.incomingInvite());
	}

	@Test
	void groupsHearEachOtherAnywhereOthersDont() throws Exception {
		Player[] p = world(true, "Ala", "Bob", "Cyryl");
		connected(p[0], p[1]);
		connected(p[0], p[2]);
		connected(p[1], p[2]);
		p[0].voice.joinGroup("ekipa", "tajne", true);
		p[1].voice.joinGroup("Ekipa", "tajne", false);
		p[2].voice.joinGroup("ekipa", "zle-haslo", false);
		await("Ala i Bob w grupie", () -> p[0].voice.inMyGroup(p[0].net.peer(p[1].id)) && p[1].voice.inMyGroup(p[1].net.peer(p[0].id)));
		assertFalse(p[0].voice.inMyGroup(p[0].net.peer(p[2].id)), "złe hasło = inna grupa");

		// Bob daleko, i tak słyszy (grupa działa bez względu na odległość)
		double[] far = {5000, 64, 0};
		for (Player q : p) q.pos.put(p[1].id, far);
		p[0].voice.onEncoded(new byte[] {7, 7}, 1);
		await("Bob słyszy grupę", () -> p[1].audio.isSpeaking(p[0].id));
		Thread.sleep(300);
		assertFalse(p[2].audio.isSpeaking(p[0].id));
		assertTrue(p[1].sounds.contains(Voice.Sound.JOIN));
	}

	@Test
	void mutedPlayerIsNotHeard() throws Exception {
		Player[] p = world(true, "Ala", "Bob");
		connected(p[0], p[1]);
		p[1].config.mutedPlayers.put(p[0].id.toString(), true);
		p[0].voice.onEncoded(new byte[] {1}, 1);
		Thread.sleep(500);
		assertFalse(p[1].audio.isSpeaking(p[0].id));
	}

	@Test
	void playerLeavingTabListIsRemoved() throws Exception {
		Player[] p = world(true, "Ala", "Bob");
		connected(p[0], p[1]);
		p[0].online = Set.of(p[0].id);
		await("Bob usunięty", () -> p[0].net.peer(p[1].id) == null);
		assertNotNull(p[1].net.peer(p[0].id));
	}

	@Test
	void groupIdIsStable() {
		assertArrayEquals(Voice.groupIdFor("Ekipa", "x"), Voice.groupIdFor("ekipa", "x"));
		assertFalse(java.util.Arrays.equals(Voice.groupIdFor("ekipa", "x"), Voice.groupIdFor("ekipa", "y")));
	}
}
