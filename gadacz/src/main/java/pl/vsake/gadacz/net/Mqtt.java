package pl.vsake.gadacz.net;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Minimalny klient MQTT 3.1.1 (QoS 0) do darmowych, publicznych brokerów.
 * Służy do wzajemnego "przedstawienia się" graczy i jako przekaźnik zapasowy.
 * Sam się ponownie łączy po zerwaniu połączenia.
 */
public final class Mqtt implements AutoCloseable {
	private final String host;
	private final int port;
	private final boolean tls;
	private final BiConsumer<String, byte[]> onMessage;
	private final Set<String> topics = ConcurrentHashMap.newKeySet();
	private final Object writeLock = new Object();
	private volatile Socket socket;
	private volatile OutputStream out;
	private volatile boolean connected;
	private volatile boolean closed;
	private int nextPacketId = 1;
	private final Thread thread;

	public Mqtt(String host, int port, boolean tls, BiConsumer<String, byte[]> onMessage) {
		this.host = host;
		this.port = port;
		this.tls = tls;
		this.onMessage = onMessage;
		this.thread = new Thread(this::loop, "Gadacz-MQTT-" + host);
		this.thread.setDaemon(true);
	}

	public Mqtt start() {
		thread.start();
		return this;
	}

	public String host() {
		return host;
	}

	public boolean isConnected() {
		return connected;
	}

	public void subscribe(String topic) {
		if (topics.add(topic) && connected) {
			try {
				sendSubscribe(topic);
			} catch (IOException e) {
				dropConnection();
			}
		}
	}

	/** Wysyła wiadomość. Zwraca false, gdy brak połączenia. */
	public boolean publish(String topic, byte[] payload) {
		if (!connected) return false;
		byte[] t = topic.getBytes(StandardCharsets.UTF_8);
		ByteArrayOutputStream body = new ByteArrayOutputStream(t.length + payload.length + 2);
		body.write(t.length >> 8);
		body.write(t.length);
		body.writeBytes(t);
		body.writeBytes(payload);
		try {
			writePacket(0x30, body.toByteArray());
			return true;
		} catch (IOException e) {
			dropConnection();
			return false;
		}
	}

	private void loop() {
		long backoff = 1000;
		while (!closed) {
			try {
				connectOnce();
				backoff = 1000;
				readLoop();
			} catch (IOException e) {
				// połączenie padło, spróbujemy ponownie
			} finally {
				dropConnection();
			}
			if (closed) break;
			try {
				Thread.sleep(backoff);
			} catch (InterruptedException e) {
				break;
			}
			backoff = Math.min(backoff * 2, 30_000);
		}
	}

	private void connectOnce() throws IOException {
		Socket s;
		if (tls) {
			SSLSocket ssl = (SSLSocket) SSLSocketFactory.getDefault().createSocket();
			ssl.connect(new InetSocketAddress(host, port), 8000);
			ssl.startHandshake();
			s = ssl;
		} else {
			s = new Socket();
			s.connect(new InetSocketAddress(host, port), 8000);
		}
		s.setTcpNoDelay(true);
		s.setSoTimeout(75_000);
		socket = s;
		out = s.getOutputStream();
		DataInputStream in = new DataInputStream(s.getInputStream());

		byte[] rnd = new byte[8];
		Crypto.RANDOM.nextBytes(rnd);
		byte[] clientId = ("gadacz-" + HexFormat.of().formatHex(rnd)).getBytes(StandardCharsets.UTF_8);
		ByteArrayOutputStream b = new ByteArrayOutputStream();
		b.writeBytes(new byte[] {0, 4, 'M', 'Q', 'T', 'T', 4, 0x02, 0, 30});
		b.write(clientId.length >> 8);
		b.write(clientId.length);
		b.writeBytes(clientId);
		writePacket(0x10, b.toByteArray());

		int type = in.readUnsignedByte();
		byte[] ack = readBody(in);
		if ((type & 0xF0) != 0x20 || ack.length < 2 || ack[1] != 0) throw new IOException("broker odrzucił połączenie");
		connected = true;
		for (String t : topics) sendSubscribe(t);

		Thread pinger = new Thread(() -> {
			Socket mine = s;
			while (socket == mine && !closed) {
				try {
					Thread.sleep(20_000);
					if (socket == mine) writePacket(0xC0, new byte[0]);
				} catch (Exception e) {
					return;
				}
			}
		}, "Gadacz-MQTT-ping");
		pinger.setDaemon(true);
		pinger.start();
	}

	private void readLoop() throws IOException {
		DataInputStream in = new DataInputStream(socket.getInputStream());
		while (!closed) {
			int header = in.readUnsignedByte();
			byte[] body = readBody(in);
			if ((header & 0xF0) == 0x30) {
				int qos = (header >> 1) & 3;
				int tlen = ((body[0] & 0xFF) << 8) | (body[1] & 0xFF);
				String topic = new String(body, 2, tlen, StandardCharsets.UTF_8);
				int off = 2 + tlen + (qos > 0 ? 2 : 0);
				byte[] payload = new byte[body.length - off];
				System.arraycopy(body, off, payload, 0, payload.length);
				try {
					onMessage.accept(topic, payload);
				} catch (RuntimeException e) {
					// błąd w obsłudze jednej wiadomości nie może zabić połączenia
				}
			}
		}
	}

	private void sendSubscribe(String topic) throws IOException {
		byte[] t = topic.getBytes(StandardCharsets.UTF_8);
		ByteArrayOutputStream b = new ByteArrayOutputStream();
		int id;
		synchronized (writeLock) {
			id = nextPacketId++;
			if (nextPacketId > 0xFFFF) nextPacketId = 1;
		}
		b.write(id >> 8);
		b.write(id);
		b.write(t.length >> 8);
		b.write(t.length);
		b.writeBytes(t);
		b.write(0);
		writePacket(0x82, b.toByteArray());
	}

	private void writePacket(int header, byte[] body) throws IOException {
		OutputStream o = out;
		if (o == null) throw new IOException("brak połączenia");
		ByteArrayOutputStream pkt = new ByteArrayOutputStream(body.length + 5);
		pkt.write(header);
		int len = body.length;
		do {
			int digit = len % 128;
			len /= 128;
			if (len > 0) digit |= 0x80;
			pkt.write(digit);
		} while (len > 0);
		pkt.writeBytes(body);
		synchronized (writeLock) {
			o.write(pkt.toByteArray());
			o.flush();
		}
	}

	private static byte[] readBody(DataInputStream in) throws IOException {
		int len = 0;
		int mul = 1;
		for (int i = 0; i < 4; i++) {
			int d = in.read();
			if (d < 0) throw new EOFException();
			len += (d & 0x7F) * mul;
			if ((d & 0x80) == 0) break;
			mul *= 128;
		}
		if (len > 1 << 20) throw new IOException("za duży pakiet");
		byte[] body = new byte[len];
		in.readFully(body);
		return body;
	}

	private void dropConnection() {
		connected = false;
		Socket s = socket;
		socket = null;
		out = null;
		if (s != null) {
			try {
				s.close();
			} catch (IOException ignored) {
			}
		}
	}

	@Override
	public void close() {
		closed = true;
		try {
			if (connected) writePacket(0xE0, new byte[0]);
		} catch (IOException ignored) {
		}
		dropConnection();
		thread.interrupt();
	}
}
