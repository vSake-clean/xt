package pl.vsake.gadacz;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import pl.vsake.gadacz.audio.AudioEngine;
import pl.vsake.gadacz.net.FakeBroker;
import pl.vsake.gadacz.net.Peer;
import pl.vsake.gadacz.net.PeerManager;

/** Wirtualny świat do testów: atrapy brokerów + wirtualni gracze z prawdziwym Voice/PeerManager/AudioEngine. */
public final class TestWorld implements AutoCloseable {
	public final List<FakeBroker> brokers = new ArrayList<>();
	public final List<Player> players = new CopyOnWriteArrayList<>();

	static {
		System.setProperty("gadacz.loopback", "true");
	}

	public TestWorld() throws Exception {
		this(1);
	}

	public TestWorld(int brokerCount) throws Exception {
		for (int i = 0; i < brokerCount; i++) brokers.add(new FakeBroker());
	}

	public final class Player implements Voice.Game {
		public final UUID id;
		public final String name;
		public final Config config = new Config();
		public final Map<UUID, double[]> pos = new ConcurrentHashMap<>();
		public volatile Set<UUID> online = Set.of();
		public final Map<UUID, String> names = new ConcurrentHashMap<>();
		public final List<String> messages = new CopyOnWriteArrayList<>();
		public final List<Voice.Sound> sounds = new CopyOnWriteArrayList<>();
		public final AtomicLong time = new AtomicLong(1_000_000);
		public boolean canProve = true;
		public boolean direct = true;
		public List<Integer> brokerIdx = null;
		public Voice voice;
		public PeerManager net;
		public AudioEngine audio;

		Player(UUID id, String name) {
			this.id = id;
			this.name = name;
			pos.put(id, new double[] {0, 64, 0});
		}

		public Player start() throws Exception {
			voice = new Voice(this, config);
			audio = new AudioEngine(voice, voice);
			List<PeerManager.Broker> bs = new ArrayList<>();
			for (int i = 0; i < brokers.size(); i++) {
				if (brokerIdx == null || brokerIdx.contains(i)) bs.add(new PeerManager.Broker("127.0.0.1", brokers.get(i).port(), false));
			}
			net = new PeerManager(voice, new PeerManager.Options(bs, List.of(), direct, 0));
			voice.attach(net, audio);
			net.start();
			return this;
		}

		public void stop() {
			if (net != null) net.close();
			if (audio != null) audio.close();
		}

		public Peer peer(Player other) {
			return net.peer(other.id);
		}

		public boolean hears(Player other) {
			return audio.isSpeaking(other.id);
		}

		public void useFakeClock() {
			voice.clock = time::get;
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
		@Override public double[] listener() { double[] p = pos.get(id); return p == null ? null : new double[] {p[0], p[1], p[2], 0}; }
		@Override public void message(String text) { messages.add(text); }
		@Override public void inviteMessage(String fromName) { messages.add("INVITE " + fromName); }
		@Override public void sound(Voice.Sound s) { sounds.add(s); }

		@Override
		public String toString() {
			return name;
		}
	}

	/** Tworzy graczy (jeszcze nieuruchomionych), wszyscy widzą wszystkich na liście TAB, stoją w jednym miejscu. */
	public Player[] create(String... names) {
		Player[] ps = new Player[names.length];
		for (int i = 0; i < names.length; i++) {
			ps[i] = new Player(UUID.randomUUID(), names[i]);
			players.add(ps[i]);
		}
		syncTab();
		return ps;
	}

	public Player add(UUID id, String name) {
		Player p = new Player(id, name);
		players.add(p);
		return p;
	}

	/** Wszyscy widzą wszystkich (TAB + pozycje). */
	public void syncTab() {
		Set<UUID> all = new HashSet<>();
		for (Player p : players) all.add(p.id);
		for (Player p : players) {
			p.online = Set.copyOf(all);
			for (Player q : players) {
				p.names.put(q.id, q.name);
				p.pos.putIfAbsent(q.id, new double[] {0, 64, 0});
			}
		}
	}

	/** Przesuwa gracza u wszystkich (tak, jak widzi to każdy klient). */
	public void move(Player who, double x, double y, double z) {
		for (Player p : players) p.pos.put(who.id, new double[] {x, y, z});
	}

	public Player[] start(String... names) throws Exception {
		Player[] ps = create(names);
		for (Player p : ps) p.start();
		return ps;
	}

	public static void await(String what, BooleanSupplier cond) throws InterruptedException {
		await(what, 15_000, cond);
	}

	public static void await(String what, long ms, BooleanSupplier cond) throws InterruptedException {
		long until = System.currentTimeMillis() + ms;
		while (System.currentTimeMillis() < until) {
			if (cond.getAsBoolean()) return;
			Thread.sleep(25);
		}
		throw new AssertionError("Nie doczekano się: " + what);
	}

	public static void connected(Player a, Player b) throws InterruptedException {
		await(a + " <-> " + b, () -> a.net.peer(b.id) != null && b.net.peer(a.id) != null);
	}

	public static void allConnected(Player... ps) throws InterruptedException {
		for (int i = 0; i < ps.length; i++) for (int j = i + 1; j < ps.length; j++) connected(ps[i], ps[j]);
	}

	public static void direct(Player a, Player b) throws InterruptedException {
		await(a + " bezpośrednio " + b, () -> a.peer(b) != null && b.peer(a) != null
				&& a.peer(b).link() == Peer.Link.DIRECT && b.peer(a).link() == Peer.Link.DIRECT);
	}

	@Override
	public void close() throws Exception {
		for (Player p : players) p.stop();
		for (FakeBroker b : brokers) b.close();
	}
}
