package pl.vsake.gadacz.net;

import static org.junit.jupiter.api.Assertions.*;
import static pl.vsake.gadacz.TestWorld.await;

import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MqttTest {
	record Msg(String topic, byte[] payload) {}

	private static Mqtt client(FakeBroker b, List<Msg> sink) {
		return new Mqtt("127.0.0.1", b.port(), false, (t, p) -> sink.add(new Msg(t, p))).start();
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 1, 100, 127, 128, 129, 16_383, 16_384, 16_385, 200_000})
	void payloadSizesAcrossLengthEncodings(int size) throws Exception {
		try (FakeBroker b = new FakeBroker()) {
			List<Msg> got = new CopyOnWriteArrayList<>();
			try (Mqtt sub = client(b, got); Mqtt pub = client(b, new CopyOnWriteArrayList<>())) {
				sub.subscribe("t/a");
				await("połączenie", () -> sub.isConnected() && pub.isConnected());
				Thread.sleep(100);
				byte[] data = new byte[size];
				new Random(size).nextBytes(data);
				assertTrue(pub.publish("t/a", data));
				await("wiadomość", () -> !got.isEmpty());
				assertEquals("t/a", got.get(0).topic());
				assertArrayEquals(data, got.get(0).payload());
			}
		}
	}

	@Test
	void manyMessagesArriveInOrder() throws Exception {
		try (FakeBroker b = new FakeBroker()) {
			List<Msg> got = new CopyOnWriteArrayList<>();
			try (Mqtt sub = client(b, got); Mqtt pub = client(b, new CopyOnWriteArrayList<>())) {
				sub.subscribe("kolej");
				await("połączenie", () -> sub.isConnected() && pub.isConnected());
				Thread.sleep(100);
				for (int i = 0; i < 2000; i++) pub.publish("kolej", new byte[] {(byte) (i >> 8), (byte) i});
				await("2000 wiadomości", () -> got.size() == 2000);
				for (int i = 0; i < 2000; i++) {
					byte[] p = got.get(i).payload();
					assertEquals(i, ((p[0] & 0xFF) << 8) | (p[1] & 0xFF));
				}
			}
		}
	}

	@Test
	void topicsAreIsolatedAndMultipleSubscribersReceive() throws Exception {
		try (FakeBroker b = new FakeBroker()) {
			List<Msg> a = new CopyOnWriteArrayList<>();
			List<Msg> c = new CopyOnWriteArrayList<>();
			List<Msg> other = new CopyOnWriteArrayList<>();
			try (Mqtt sa = client(b, a); Mqtt sc = client(b, c); Mqtt so = client(b, other); Mqtt pub = client(b, new CopyOnWriteArrayList<>())) {
				sa.subscribe("wspolny");
				sc.subscribe("wspolny");
				so.subscribe("inny");
				await("połączenie", () -> sa.isConnected() && sc.isConnected() && so.isConnected() && pub.isConnected());
				Thread.sleep(100);
				pub.publish("wspolny", new byte[] {1});
				await("obaj dostali", () -> a.size() == 1 && c.size() == 1);
				Thread.sleep(200);
				assertTrue(other.isEmpty(), "inny temat nic nie dostał");
			}
		}
	}

	@Test
	void subscribeAfterConnectWorks() throws Exception {
		try (FakeBroker b = new FakeBroker()) {
			List<Msg> got = new CopyOnWriteArrayList<>();
			try (Mqtt sub = client(b, got); Mqtt pub = client(b, new CopyOnWriteArrayList<>())) {
				await("połączenie", () -> sub.isConnected() && pub.isConnected());
				sub.subscribe("pozniej");
				Thread.sleep(150);
				pub.publish("pozniej", new byte[] {7});
				await("wiadomość", () -> got.size() == 1);
			}
		}
	}

	@Test
	void publishWithoutConnectionReturnsFalse() {
		try (Mqtt m = new Mqtt("127.0.0.1", 1, false, (t, p) -> {})) {
			assertFalse(m.isConnected());
			assertFalse(m.publish("x", new byte[] {1}));
		}
	}

	@Test
	void reconnectsAfterBrokerRestart() throws Exception {
		FakeBroker b = new FakeBroker();
		int port = b.port();
		List<Msg> got = new CopyOnWriteArrayList<>();
		try (Mqtt sub = new Mqtt("127.0.0.1", port, false, (t, p) -> got.add(new Msg(t, p))).start()) {
			sub.subscribe("po-restarcie");
			await("połączenie", sub::isConnected);
			b.close();
			await("rozłączenie zauważone", () -> !sub.isConnected());
			try (FakeBroker b2 = rebind(port); Mqtt pub = new Mqtt("127.0.0.1", port, false, (t, p) -> {}).start()) {
				await("ponowne połączenie", 20_000, () -> sub.isConnected() && pub.isConnected());
				Thread.sleep(200);
				pub.publish("po-restarcie", new byte[] {42});
				await("wiadomość po restarcie (subskrypcja odnowiona)", () -> got.size() == 1);
			}
		}
	}

	/** Ten sam port może być na chwilę zajęty (np. klient łączący się ponownie trafi sam na siebie) – próbujemy kilka razy. */
	private static FakeBroker rebind(int port) throws Exception {
		for (int i = 0; ; i++) {
			try {
				return new FakeBroker(port);
			} catch (java.net.BindException e) {
				if (i > 100) throw e;
				Thread.sleep(50);
			}
		}
	}

	@Test
	void unicodeTopics() throws Exception {
		try (FakeBroker b = new FakeBroker()) {
			List<Msg> got = new CopyOnWriteArrayList<>();
			try (Mqtt sub = client(b, got); Mqtt pub = client(b, new CopyOnWriteArrayList<>())) {
				sub.subscribe("gadacz/zażółć");
				await("połączenie", () -> sub.isConnected() && pub.isConnected());
				Thread.sleep(100);
				pub.publish("gadacz/zażółć", new byte[] {1});
				await("wiadomość", () -> got.size() == 1);
				assertEquals("gadacz/zażółć", got.get(0).topic());
			}
		}
	}
}
