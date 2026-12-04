package pl.vsake.gadacz.net;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/** Drugi gracz z modem, z którym mamy (lub zestawiamy) połączenie. */
public final class Peer {
	public enum Link { CONNECTING, DIRECT, RELAY }

	public final UUID uuid;
	public final String name;
	public final long session;
	public final byte[] publicKey;
	final byte[] sendKey;
	final byte[] recvKey;
	final String topic;
	final AtomicLong sendCounter = new AtomicLong(1);
	private long highestRecv;
	private long recvWindow;

	volatile List<InetSocketAddress> candidates = List.of();
	volatile InetSocketAddress direct;
	volatile long lastUdpRx;
	volatile long punchUntil;
	volatile long nextPunchRound;
	volatile long lastPing;
	final long createdAt = System.currentTimeMillis();

	/** Wynik sprawdzenia tożsamości przez serwery Mojang. null = jeszcze nie wiadomo. */
	public volatile Boolean verified;
	volatile int authAttempts;

	// Stan ogłaszany przez drugiego gracza (zaszyfrowany kanał).
	public volatile byte[] groupId;
	public volatile String groupName = "";
	public volatile boolean dnd;
	public volatile UUID callPartner;
	public volatile long stateVersion;

	Peer(UUID uuid, String name, long session, byte[] publicKey, byte[] sendKey, byte[] recvKey, String topic) {
		this.uuid = uuid;
		this.name = name;
		this.session = session;
		this.publicKey = publicKey;
		this.sendKey = sendKey;
		this.recvKey = recvKey;
		this.topic = topic;
	}

	public Link link() {
		if (direct != null) return Link.DIRECT;
		return System.currentTimeMillis() - createdAt < 12_000 ? Link.CONNECTING : Link.RELAY;
	}

	/** Ochrona przed powtórzeniem pakietu (także ten sam pakiet przyszły dwiema drogami). */
	synchronized boolean acceptCounter(long c) {
		if (c <= 0) return false;
		if (c > highestRecv) {
			long shift = c - highestRecv;
			recvWindow = shift >= 64 ? 0 : recvWindow << shift;
			recvWindow |= 1;
			highestRecv = c;
			return true;
		}
		long diff = highestRecv - c;
		if (diff >= 64) return false;
		long bit = 1L << diff;
		if ((recvWindow & bit) != 0) return false;
		recvWindow |= bit;
		return true;
	}
}
