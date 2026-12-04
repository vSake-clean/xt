package pl.vsake.gadacz.net;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Malutki broker MQTT 3.1.1 (QoS 0) do testów, zamiast publicznego brokera. */
public final class FakeBroker implements AutoCloseable {
	private final ServerSocket server;
	private final Map<Socket, Set<String>> subs = new ConcurrentHashMap<>();
	public final AtomicInteger published = new AtomicInteger();

	public FakeBroker() throws IOException {
		this(0);
	}

	public FakeBroker(int port) throws IOException {
		server = new ServerSocket();
		server.setReuseAddress(true);
		server.bind(new java.net.InetSocketAddress("127.0.0.1", port));
		Thread t = new Thread(this::acceptLoop, "fake-broker");
		t.setDaemon(true);
		t.start();
	}

	public int port() {
		return server.getLocalPort();
	}

	private void acceptLoop() {
		while (!server.isClosed()) {
			try {
				Socket s = server.accept();
				subs.put(s, ConcurrentHashMap.newKeySet());
				Thread t = new Thread(() -> client(s), "fake-broker-client");
				t.setDaemon(true);
				t.start();
			} catch (IOException e) {
				return;
			}
		}
	}

	private void client(Socket s) {
		try (s) {
			DataInputStream in = new DataInputStream(s.getInputStream());
			while (true) {
				int h = in.readUnsignedByte();
				int len = 0, mul = 1, d;
				do {
					d = in.readUnsignedByte();
					len += (d & 0x7F) * mul;
					mul *= 128;
				} while ((d & 0x80) != 0);
				byte[] body = new byte[len];
				in.readFully(body);
				switch (h & 0xF0) {
					case 0x10 -> write(s, 0x20, new byte[] {0, 0});
					case 0x80 -> {
						int tl = ((body[2] & 0xFF) << 8) | (body[3] & 0xFF);
						subs.get(s).add(new String(body, 4, tl, StandardCharsets.UTF_8));
						write(s, 0x90, new byte[] {body[0], body[1], 0});
					}
					case 0x30 -> {
						published.incrementAndGet();
						int tl = ((body[0] & 0xFF) << 8) | (body[1] & 0xFF);
						String topic = new String(body, 2, tl, StandardCharsets.UTF_8);
						for (Map.Entry<Socket, Set<String>> e : subs.entrySet()) {
							if (e.getValue().contains(topic)) {
								try {
									write(e.getKey(), 0x30, body);
								} catch (IOException ignored) {
								}
							}
						}
					}
					case 0xC0 -> write(s, 0xD0, new byte[0]);
					case 0xE0 -> {
						return;
					}
					default -> {
					}
				}
			}
		} catch (IOException e) {
			// klient się rozłączył
		} finally {
			subs.remove(s);
		}
	}

	private static void write(Socket s, int h, byte[] body) throws IOException {
		ByteArrayOutputStream b = new ByteArrayOutputStream();
		b.write(h);
		int len = body.length;
		do {
			int dd = len % 128;
			len /= 128;
			if (len > 0) dd |= 0x80;
			b.write(dd);
		} while (len > 0);
		b.writeBytes(body);
		synchronized (s) {
			OutputStream o = s.getOutputStream();
			o.write(b.toByteArray());
			o.flush();
		}
	}

	@Override
	public void close() throws IOException {
		server.close();
		for (Socket s : subs.keySet()) s.close();
	}
}
