package pl.vsake.gadacz.net;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Łączy graczy z modem bez żadnego serwera moda:
 * <ol>
 * <li>każdy gracz nasłuchuje na swoim "adresie" (temacie) na darmowych publicznych brokerach MQTT,</li>
 * <li>gdy widzimy kogoś na liście graczy (TAB), wysyłamy mu "cześć" z kluczem szyfrującym,</li>
 * <li>wymieniamy adresy (STUN) i przebijamy się przez routery, żeby głos leciał bezpośrednio (UDP),</li>
 * <li>jeśli się nie da, głos leci zaszyfrowany przez publiczny broker (przekaźnik zapasowy).</li>
 * </ol>
 */
public final class PeerManager implements AutoCloseable {
	private static final Logger LOG = LoggerFactory.getLogger("gadacz");

	static final byte MAGIC = 0x47;
	static final byte VERSION = 1;
	static final byte T_HELLO = 1;
	static final byte T_SEALED = 2;

	static final byte I_PING = 1;
	static final byte I_PONG = 2;
	static final byte I_CANDS = 3;
	static final byte I_AUTH_REQ = 4;
	static final byte I_AUTH_OK = 5;
	static final byte I_AUTH_FAIL = 6;
	static final byte I_BYE = 7;
	/** Typy od 16 w górę są przekazywane do {@link Host#onPacket}. */
	public static final byte FIRST_APP_TYPE = 16;

	private static final int SEALED_HEADER = 3 + 8 + 8;

	public interface Host {
		UUID selfId();

		String selfName();

		/** Gracze z listy TAB na aktualnym serwerze (bezpieczne wątkowo). */
		Set<UUID> onlinePlayers();

		/** Nazwa z listy TAB albo null. */
		String nameOf(UUID id);

		/** Udowodnij serwerom Mojang, że to my (joinServer). */
		boolean proveIdentity(String serverId);

		/** Sprawdź u Mojang, czy gracz o tej nazwie naprawdę ma to UUID (hasJoined). */
		boolean verifyIdentity(String name, UUID id, String serverId);

		void onPeerAdded(Peer p);

		void onPeerRemoved(Peer p);

		void onPeerChanged(Peer p);

		void onPacket(Peer p, byte type, ByteBuffer body);
	}

	public record Broker(String host, int port, boolean tls) {}

	public record Options(List<Broker> brokers, List<String> stunServers, boolean allowDirect, int udpPort) {}

	private final Host host;
	private final Options options;
	private final UUID selfId;
	private final long session;
	private final KeyPair keys;
	private final byte[] myPub;
	private final String myTopic;
	private final List<Mqtt> brokers = new CopyOnWriteArrayList<>();
	private final Map<UUID, Peer> peers = new ConcurrentHashMap<>();
	private final Map<Long, Peer> bySession = new ConcurrentHashMap<>();
	private final Map<UUID, long[]> helloState = new ConcurrentHashMap<>();
	private final Map<UUID, Long> lastHelloReply = new ConcurrentHashMap<>();
	private final Map<Long, List<byte[]>> pendingSealed = new ConcurrentHashMap<>();
	private final Map<Long, Long> pendingSealedTime = new ConcurrentHashMap<>();
	private final List<Object[]> pendingHellos = Collections.synchronizedList(new ArrayList<>());
	private final Set<InetSocketAddress> publicAddrs = ConcurrentHashMap.newKeySet();
	private final Map<String, byte[]> stunTx = new ConcurrentHashMap<>();
	private final ScheduledExecutorService timer;
	private final ExecutorService auth;
	private DatagramSocket udp;
	private volatile boolean closed;
	private long lastProve;
	private boolean lastProveOk;

	public PeerManager(Host host, Options options) {
		this.host = host;
		this.options = options;
		this.selfId = host.selfId();
		this.session = Crypto.RANDOM.nextLong() & Long.MAX_VALUE | 1;
		this.keys = Crypto.newKeyPair();
		this.myPub = Crypto.rawPublic(keys.getPublic());
		this.myTopic = topicFor(selfId);
		this.timer = Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "Gadacz-net"));
		this.auth = Executors.newFixedThreadPool(2, r -> daemon(r, "Gadacz-auth"));
	}

	private static Thread daemon(Runnable r, String name) {
		Thread t = new Thread(r, name);
		t.setDaemon(true);
		return t;
	}

	public static String topicFor(UUID id) {
		byte[] h = Crypto.sha256(("gadacz-topic:" + id).getBytes(StandardCharsets.UTF_8));
		return "gadacz/v1/" + HexFormat.of().formatHex(h, 0, 16);
	}

	static String authServerId(byte[] pub) {
		return Crypto.sha1Hex("gadacz-auth".getBytes(StandardCharsets.UTF_8), pub);
	}

	public void start() throws SocketException {
		if (options.allowDirect()) {
			udp = new DatagramSocket(new InetSocketAddress(options.udpPort()));
			Thread rx = daemon(this::udpLoop, "Gadacz-UDP");
			rx.start();
		}
		for (Broker b : options.brokers()) {
			Mqtt m = new Mqtt(b.host(), b.port(), b.tls(), this::onMqtt);
			m.subscribe(myTopic);
			brokers.add(m.start());
		}
		timer.scheduleWithFixedDelay(this::safeDiscovery, 300, 1000, TimeUnit.MILLISECONDS);
		timer.scheduleWithFixedDelay(this::safePunch, 250, 250, TimeUnit.MILLISECONDS);
		if (udp != null && !options.stunServers().isEmpty()) {
			timer.scheduleWithFixedDelay(this::queryStun, 0, 120, TimeUnit.SECONDS);
		}
	}

	public Collection<Peer> peers() {
		return peers.values();
	}

	public Peer peer(UUID id) {
		return peers.get(id);
	}

	public int connectedBrokers() {
		int n = 0;
		for (Mqtt m : brokers) if (m.isConnected()) n++;
		return n;
	}

	public int totalBrokers() {
		return brokers.size();
	}

	// ------------------------------------------------------------------ wysyłanie

	/**
	 * Wysyła zaszyfrowany pakiet. Niezawodne (sterowanie) idą bezpośrednio i przez brokery,
	 * zawodne (głos) bezpośrednio, a gdy się nie da, przez jeden broker.
	 */
	public void send(Peer p, byte type, byte[] body, boolean reliable) {
		byte[] frame = seal(p, type, body);
		InetSocketAddress d = p.direct;
		if (d != null) udpSend(frame, d);
		if (reliable) {
			for (Mqtt m : brokers) m.publish(p.topic, frame);
		} else if (d == null) {
			for (Mqtt m : brokers) {
				if (m.publish(p.topic, frame)) break;
			}
		}
	}

	public void broadcast(byte type, byte[] body) {
		for (Peer p : peers.values()) send(p, type, body, true);
	}

	private byte[] seal(Peer p, byte type, byte[] body) {
		long counter = p.sendCounter.getAndIncrement();
		ByteBuffer hdr = ByteBuffer.allocate(SEALED_HEADER);
		hdr.put(MAGIC).put(VERSION).put(T_SEALED).putLong(session).putLong(counter);
		byte[] aad = hdr.array();
		byte[] plain = new byte[body.length + 1];
		plain[0] = type;
		System.arraycopy(body, 0, plain, 1, body.length);
		byte[] ct = Crypto.seal(p.sendKey, counter, aad, plain);
		byte[] frame = new byte[aad.length + ct.length];
		System.arraycopy(aad, 0, frame, 0, aad.length);
		System.arraycopy(ct, 0, frame, aad.length, ct.length);
		return frame;
	}

	private void udpSend(byte[] frame, InetSocketAddress to) {
		DatagramSocket s = udp;
		if (s == null) return;
		try {
			s.send(new DatagramPacket(frame, frame.length, to));
		} catch (IOException | IllegalArgumentException e) {
			// np. brak IPv6 – ignorujemy ten adres
		}
	}

	private void sendHello(UUID to, boolean reply) {
		byte[] name = host.selfName().getBytes(StandardCharsets.UTF_8);
		ByteBuffer b = ByteBuffer.allocate(3 + 8 + 16 + 32 + 1 + 1 + Math.min(name.length, 64));
		b.put(MAGIC).put(VERSION).put(T_HELLO).putLong(session);
		b.putLong(selfId.getMostSignificantBits()).putLong(selfId.getLeastSignificantBits());
		b.put(myPub).put((byte) (reply ? 1 : 0)).put((byte) Math.min(name.length, 64)).put(name, 0, Math.min(name.length, 64));
		String topic = topicFor(to);
		for (Mqtt m : brokers) m.publish(topic, b.array());
	}

	// ------------------------------------------------------------------ odbieranie

	private void onMqtt(String topic, byte[] payload) {
		if (topic.equals(myTopic)) handleFrame(payload, payload.length, null);
	}

	private void udpLoop() {
		byte[] buf = new byte[4096];
		while (!closed) {
			DatagramPacket pkt = new DatagramPacket(buf, buf.length);
			try {
				udp.receive(pkt);
			} catch (IOException e) {
				if (closed) return;
				continue;
			}
			InetSocketAddress from = (InetSocketAddress) pkt.getSocketAddress();
			int len = pkt.getLength();
			try {
				if (Stun.isStun(buf, len)) {
					onStun(buf, len);
				} else {
					handleFrame(Arrays.copyOf(buf, len), len, from);
				}
			} catch (RuntimeException e) {
				LOG.debug("Gadacz: zły pakiet UDP", e);
			}
		}
	}

	void handleFrame(byte[] d, int len, InetSocketAddress fromUdp) {
		if (len < 3 || d[0] != MAGIC || d[1] != VERSION) return;
		if (d[2] == T_HELLO && fromUdp == null) {
			onHello(d, len);
		} else if (d[2] == T_SEALED && len > SEALED_HEADER + 16) {
			ByteBuffer b = ByteBuffer.wrap(d, 3, 16);
			long sess = b.getLong();
			long counter = b.getLong();
			Peer p = bySession.get(sess);
			if (p == null) {
				if (fromUdp == null) bufferUnknown(sess, d);
				return;
			}
			byte[] plain = Crypto.open(p.recvKey, counter, Arrays.copyOf(d, SEALED_HEADER), d, SEALED_HEADER, len - SEALED_HEADER);
			if (plain == null || plain.length < 1 || !p.acceptCounter(counter)) return;
			onSealed(p, plain, fromUdp);
		}
	}

	private void bufferUnknown(long sess, byte[] frame) {
		// ograniczenie: obcy mogą wysyłać śmieci na nasz temat – nie dajemy zapchać pamięci
		if (!pendingSealed.containsKey(sess) && pendingSealed.size() >= 64) return;
		List<byte[]> list = pendingSealed.computeIfAbsent(sess, k -> Collections.synchronizedList(new ArrayList<>()));
		pendingSealedTime.putIfAbsent(sess, System.currentTimeMillis());
		if (list.size() < 32) list.add(frame);
	}

	private void onSealed(Peer p, byte[] plain, InetSocketAddress fromUdp) {
		long now = System.currentTimeMillis();
		byte type = plain[0];
		ByteBuffer body = ByteBuffer.wrap(plain, 1, plain.length - 1).slice();
		if (fromUdp != null) {
			p.lastUdpRx = now;
			if (type == I_PING) {
				udpSend(seal(p, I_PONG, new byte[0]), fromUdp);
				return;
			}
			if (type == I_PONG) {
				if (!fromUdp.equals(p.direct)) {
					boolean wasRelay = p.direct == null;
					p.direct = fromUdp;
					if (wasRelay) LOG.info("Gadacz: bezpośrednie połączenie z {} ({})", p.name, fromUdp);
					host.onPeerChanged(p);
				}
				return;
			}
		}
		switch (type) {
			case I_PING, I_PONG -> {
				// przez brokera nic nie znaczą
			}
			case I_CANDS -> {
				List<InetSocketAddress> list = new ArrayList<>();
				int n = body.get() & 0xFF;
				for (int i = 0; i < n && body.remaining() > 3; i++) {
					int alen = body.get() & 0xFF;
					if (alen != 4 && alen != 16) break;
					byte[] a = new byte[alen];
					body.get(a);
					int port = body.getShort() & 0xFFFF;
					try {
						list.add(new InetSocketAddress(InetAddress.getByAddress(a), port));
					} catch (IOException ignored) {
					}
				}
				p.candidates = List.copyOf(list);
				p.punchUntil = now + 10_000;
				p.nextPunchRound = now + 30_000;
			}
			case I_AUTH_REQ -> auth.submit(() -> send(p, proveOnce() ? I_AUTH_OK : I_AUTH_FAIL, new byte[0], true));
			case I_AUTH_OK -> auth.submit(() -> verify(p));
			case I_AUTH_FAIL -> {
				p.verified = false;
				host.onPeerChanged(p);
			}
			case I_BYE -> {
				removePeer(p);
				helloState.put(p.uuid, new long[] {now + 300_000, 300_000});
			}
			default -> {
				if (type >= FIRST_APP_TYPE) host.onPacket(p, type, body);
			}
		}
	}

	private synchronized void onHello(byte[] d, int len) {
		if (len < 3 + 8 + 16 + 32 + 2) return;
		ByteBuffer b = ByteBuffer.wrap(d, 3, len - 3);
		long sess = b.getLong();
		UUID id = new UUID(b.getLong(), b.getLong());
		byte[] pub = new byte[32];
		b.get(pub);
		boolean reply = b.get() == 1;
		int nlen = b.get() & 0xFF;
		if (nlen > b.remaining()) return;
		String helloName = new String(d, b.position(), nlen, StandardCharsets.UTF_8);
		if (id.equals(selfId) || sess == session) return;
		if (!host.onlinePlayers().contains(id)) {
			// lista TAB mogła jeszcze nie dojść; spróbujemy za chwilę
			if (pendingHellos.size() < 64) pendingHellos.add(new Object[] {System.currentTimeMillis(), Arrays.copyOf(d, len)});
			return;
		}
		long now = System.currentTimeMillis();
		Peer old = peers.get(id);
		if (old != null && old.session == sess && Arrays.equals(old.publicKey, pub)) {
			Long last = lastHelloReply.get(id);
			if (!reply && (last == null || now - last > 3000)) {
				lastHelloReply.put(id, now);
				sendHello(id, true);
				sendCandidates(old);
				host.onPeerAdded(old);
			}
			return;
		}
		Peer p;
		try {
			PublicKey theirs = Crypto.publicFromRaw(pub);
			byte[] shared = Crypto.sharedSecret(keys.getPrivate(), theirs);
			byte[] sendKey = Crypto.directionKey(shared, session, sess, myPub, pub);
			byte[] recvKey = Crypto.directionKey(shared, sess, session, pub, myPub);
			String tabName = host.nameOf(id);
			p = new Peer(id, tabName != null ? tabName : helloName, sess, pub, sendKey, recvKey, topicFor(id));
		} catch (GeneralSecurityException e) {
			return;
		}
		if (old != null) removePeer(old);
		peers.put(id, p);
		bySession.put(sess, p);
		helloState.remove(id);
		if (!reply) {
			lastHelloReply.put(id, now);
			sendHello(id, true);
		}
		LOG.info("Gadacz: połączono z {}", p.name);
		host.onPeerAdded(p);
		sendCandidates(p);
		send(p, I_AUTH_REQ, new byte[0], true);
		List<byte[]> waiting = pendingSealed.remove(sess);
		pendingSealedTime.remove(sess);
		if (waiting != null) {
			for (byte[] f : List.copyOf(waiting)) handleFrame(f, f.length, null);
		}
	}

	private void removePeer(Peer p) {
		if (peers.remove(p.uuid, p)) {
			bySession.remove(p.session, p);
			host.onPeerRemoved(p);
		}
	}

	// ------------------------------------------------------------------ tożsamość (Mojang)

	private synchronized boolean proveOnce() {
		long now = System.currentTimeMillis();
		if (lastProveOk && now - lastProve < 10_000) return true;
		lastProveOk = host.proveIdentity(authServerId(myPub));
		lastProve = now;
		return lastProveOk;
	}

	private void verify(Peer p) {
		boolean ok = host.verifyIdentity(p.name, p.uuid, authServerId(p.publicKey));
		if (!ok && ++p.authAttempts < 3) {
			timer.schedule(() -> send(p, I_AUTH_REQ, new byte[0], true), 4, TimeUnit.SECONDS);
			return;
		}
		p.verified = ok;
		host.onPeerChanged(p);
	}

	// ------------------------------------------------------------------ adresy i przebijanie NAT

	private void sendCandidates(Peer p) {
		if (udp == null) return;
		List<InetSocketAddress> mine = myCandidates();
		ByteBuffer b = ByteBuffer.allocate(1 + mine.size() * 19);
		b.put((byte) mine.size());
		for (InetSocketAddress a : mine) {
			byte[] raw = a.getAddress().getAddress();
			b.put((byte) raw.length).put(raw).putShort((short) a.getPort());
		}
		send(p, I_CANDS, Arrays.copyOf(b.array(), b.position()), true);
	}

	List<InetSocketAddress> myCandidates() {
		Set<InetSocketAddress> out = new LinkedHashSet<>(publicAddrs);
		int port = udp.getLocalPort();
		try {
			for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
				if (!ni.isUp() || ni.isVirtual()) continue;
				for (InetAddress a : Collections.list(ni.getInetAddresses())) {
					if (a.isLinkLocalAddress() || a.isMulticastAddress() || a.isAnyLocalAddress()) continue;
					if (a.isLoopbackAddress() && !Boolean.getBoolean("gadacz.loopback")) continue;
					if (a instanceof Inet6Address v6) a = InetAddress.getByAddress(v6.getAddress());
					if (a instanceof Inet4Address || a instanceof Inet6Address) out.add(new InetSocketAddress(a, port));
				}
			}
		} catch (IOException ignored) {
		}
		List<InetSocketAddress> list = new ArrayList<>(out);
		return list.size() > 12 ? list.subList(0, 12) : list;
	}

	private void queryStun() {
		for (String server : options.stunServers()) {
			try {
				int colon = server.lastIndexOf(':');
				InetSocketAddress addr = new InetSocketAddress(server.substring(0, colon), Integer.parseInt(server.substring(colon + 1)));
				if (addr.isUnresolved()) continue;
				byte[] tx = new byte[12];
				Crypto.RANDOM.nextBytes(tx);
				stunTx.put(HexFormat.of().formatHex(tx), tx);
				byte[] req = Stun.bindingRequest(tx);
				udp.send(new DatagramPacket(req, req.length, addr));
			} catch (IOException | RuntimeException e) {
				LOG.debug("Gadacz: STUN {} nie odpowiada", server);
			}
		}
	}

	private void onStun(byte[] d, int len) {
		byte[] tx = Arrays.copyOfRange(d, 8, 20);
		if (stunTx.remove(HexFormat.of().formatHex(tx)) == null) return;
		InetSocketAddress a = Stun.parseResponse(d, len, tx);
		if (a != null && publicAddrs.add(a)) {
			LOG.info("Gadacz: publiczny adres {}", a);
			for (Peer p : peers.values()) sendCandidates(p);
		}
	}

	private void safePunch() {
		try {
			punch();
		} catch (RuntimeException e) {
			LOG.warn("Gadacz: błąd przebijania NAT", e);
		}
	}

	private void punch() {
		if (udp == null) return;
		long now = System.currentTimeMillis();
		for (Peer p : peers.values()) {
			InetSocketAddress d = p.direct;
			if (d != null) {
				if (now - p.lastUdpRx > 7000) {
					p.direct = null;
					p.punchUntil = now + 8000;
					p.nextPunchRound = now + 30_000;
					LOG.info("Gadacz: {} – połączenie bezpośrednie zerwane, przechodzę na przekaźnik", p.name);
					host.onPeerChanged(p);
				} else if (now - p.lastPing > 2000) {
					p.lastPing = now;
					udpSend(seal(p, I_PING, new byte[0]), d);
				}
			} else if (now < p.punchUntil) {
				for (InetSocketAddress c : p.candidates) udpSend(seal(p, I_PING, new byte[0]), c);
			} else if (now >= p.nextPunchRound && !p.candidates.isEmpty()) {
				p.punchUntil = now + 6000;
				p.nextPunchRound = now + 30_000;
			}
		}
	}

	// ------------------------------------------------------------------ wykrywanie graczy

	private void safeDiscovery() {
		try {
			discovery();
		} catch (RuntimeException e) {
			LOG.warn("Gadacz: błąd wykrywania graczy", e);
		}
	}

	private void discovery() {
		long now = System.currentTimeMillis();
		Set<UUID> online = host.onlinePlayers();
		for (Peer p : List.copyOf(peers.values())) {
			if (!online.contains(p.uuid)) removePeer(p);
		}
		helloState.keySet().retainAll(online);

		synchronized (pendingHellos) {
			Iterator<Object[]> it = pendingHellos.iterator();
			List<byte[]> retry = new ArrayList<>();
			while (it.hasNext()) {
				Object[] e = it.next();
				if (now - (long) e[0] > 10_000) {
					it.remove();
					continue;
				}
				byte[] f = (byte[]) e[1];
				ByteBuffer b = ByteBuffer.wrap(f, 11, 16);
				if (online.contains(new UUID(b.getLong(), b.getLong()))) {
					it.remove();
					retry.add(f);
				}
			}
			for (byte[] f : retry) timer.execute(() -> handleFrame(f, f.length, null));
		}
		pendingSealedTime.entrySet().removeIf(e -> {
			if (now - e.getValue() > 15_000) {
				pendingSealed.remove(e.getKey());
				return true;
			}
			return false;
		});

		if (connectedBrokers() == 0) return;
		for (UUID id : online) {
			if (id.equals(selfId) || peers.containsKey(id)) continue;
			long[] st = helloState.computeIfAbsent(id, k -> new long[] {0, 0});
			if (now >= st[0]) {
				sendHello(id, false);
				st[1] = st[1] == 0 ? 15_000 : Math.min(st[1] * 2, 300_000);
				st[0] = now + st[1];
			}
		}
	}

	@Override
	public void close() {
		if (closed) return;
		for (Peer p : peers.values()) {
			try {
				send(p, I_BYE, new byte[0], true);
			} catch (RuntimeException ignored) {
			}
		}
		closed = true;
		timer.shutdownNow();
		auth.shutdownNow();
		for (Mqtt m : brokers) m.close();
		if (udp != null) udp.close();
		peers.clear();
		bySession.clear();
	}
}
