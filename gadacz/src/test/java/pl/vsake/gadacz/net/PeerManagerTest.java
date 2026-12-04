package pl.vsake.gadacz.net;

import static org.junit.jupiter.api.Assertions.*;
import static pl.vsake.gadacz.TestWorld.allConnected;
import static pl.vsake.gadacz.TestWorld.await;
import static pl.vsake.gadacz.TestWorld.connected;
import static pl.vsake.gadacz.TestWorld.direct;

import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pl.vsake.gadacz.TestWorld;
import pl.vsake.gadacz.TestWorld.Player;

/** Sieć: wykrywanie, szyfrowany uścisk dłoni, bezpośrednie i przekaźnikowe łącza, odporność na śmieci. */
class PeerManagerTest {
	@Test
	void fivePlayersFullMeshDirect() throws Exception {
		try (TestWorld w = new TestWorld()) {
			Player[] p = w.start("A1", "B2", "C3", "D4", "E5");
			allConnected(p);
			for (int i = 0; i < p.length; i++) {
				for (int j = i + 1; j < p.length; j++) direct(p[i], p[j]);
				assertEquals(4, p[i].net.peers().size());
			}
		}
	}

	@Test
	void eightPlayersOverRelayOnly() throws Exception {
		try (TestWorld w = new TestWorld()) {
			Player[] p = w.create("R1", "R2", "R3", "R4", "R5", "R6", "R7", "R8");
			for (Player x : p) {
				x.direct = false;
				x.start();
			}
			allConnected(p);
			for (Player x : p) {
				assertEquals(7, x.net.peers().size());
				for (Peer q : x.net.peers()) assertNotEquals(Peer.Link.DIRECT, q.link());
			}
			// wiadomości aplikacji przechodzą przez przekaźnik
			p[0].voice.joinGroup("relay", "", true);
			for (int i = 1; i < p.length; i++) {
				Player x = p[i];
				await("stan przez przekaźnik do " + x, () -> x.peer(p[0]).groupId != null);
			}
		}
	}

	@Test
	void waitsForTabListBeforeConnecting() throws Exception {
		try (TestWorld w = new TestWorld()) {
			Player[] p = w.create("Ala", "Bob");
			for (Player x : p) {
				x.online = Set.of(x.id);
				x.start();
			}
			Thread.sleep(1500);
			assertNull(p[0].peer(p[1]), "nie ma na liście TAB – nie łączymy");
			assertNull(p[1].peer(p[0]));
			w.syncTab();
			connected(p[0], p[1]);
		}
	}

	@Test
	void helloArrivingBeforeTabListIsRetried() throws Exception {
		try (TestWorld w = new TestWorld()) {
			Player[] p = w.create("Ala", "Bob");
			p[1].online = Set.of(p[1].id); // Bob jeszcze nie widzi Ali
			p[0].start();
			p[1].start();
			Thread.sleep(700); // hello Ali dociera do Boba za wcześnie
			p[1].online = Set.of(p[0].id, p[1].id);
			connected(p[0], p[1]);
		}
	}

	@Test
	void byeRemovesPeerImmediately() throws Exception {
		try (TestWorld w = new TestWorld()) {
			Player[] p = w.start("Ala", "Bob");
			connected(p[0], p[1]);
			p[1].stop();
			await("Ala usuwa Boba po BYE", 3000, () -> p[0].peer(p[1]) == null);
		}
	}

	@Test
	void restartWithSameAccountReconnects() throws Exception {
		try (TestWorld w = new TestWorld()) {
			Player[] p = w.start("Ala", "Bob");
			connected(p[0], p[1]);
			long oldSession = p[0].peer(p[1]).session;
			p[1].stop();
			await("usunięty", () -> p[0].peer(p[1]) == null);
			Player bob2 = w.add(p[1].id, p[1].name);
			w.syncTab();
			bob2.start();
			connected(p[0], bob2);
			assertNotEquals(oldSession, p[0].net.peer(bob2.id).session, "nowa sesja");
			direct(p[0], bob2);
		}
	}

	@Test
	void leavingTabListRemovesPeer() throws Exception {
		try (TestWorld w = new TestWorld()) {
			Player[] p = w.start("Ala", "Bob", "Cezary");
			allConnected(p);
			p[0].online = Set.of(p[0].id, p[2].id);
			await("Bob zniknął u Ali", () -> p[0].peer(p[1]) == null);
			assertNotNull(p[0].peer(p[2]), "Cezary dalej jest");
		}
	}

	@Test
	void oneCommonBrokerIsEnough() throws Exception {
		try (TestWorld w = new TestWorld(3)) {
			Player[] p = w.create("Ala", "Bob", "Cezary");
			p[0].brokerIdx = List.of(0, 1);
			p[1].brokerIdx = List.of(1, 2);
			p[2].brokerIdx = List.of(2);
			for (Player x : p) x.start();
			connected(p[0], p[1]);
			connected(p[1], p[2]);
			Thread.sleep(1500);
			assertNull(p[0].peer(p[2]), "bez wspólnego brokera nie da się znaleźć");
		}
	}

	@Test
	void survivesOneBrokerDying() throws Exception {
		try (TestWorld w = new TestWorld(2)) {
			Player[] p = w.create("Ala", "Bob");
			for (Player x : p) x.direct = false;
			for (Player x : p) x.start();
			connected(p[0], p[1]);
			w.brokers.get(0).close();
			p[0].voice.joinGroup("po-awarii", "", true);
			await("stan przez drugiego brokera", () -> p[1].peer(p[0]).groupId != null);
		}
	}

	@Test
	void oneSidedUdpFallsBackToRelay() throws Exception {
		try (TestWorld w = new TestWorld()) {
			Player[] p = w.create("Ala", "Bob");
			p[1].direct = false;
			for (Player x : p) x.start();
			connected(p[0], p[1]);
			p[0].voice.joinGroup("x", "", true);
			await("stan doszedł", () -> p[1].peer(p[0]).groupId != null);
			assertNotEquals(Peer.Link.DIRECT, p[0].peer(p[1]).link());
		}
	}

	@Test
	void identityVerification() throws Exception {
		try (TestWorld w = new TestWorld()) {
			Player[] p = w.create("Ala", "Oszust");
			p[1].canProve = false;
			for (Player x : p) x.start();
			connected(p[0], p[1]);
			await("Oszust oznaczony", () -> Boolean.FALSE.equals(p[0].peer(p[1]).verified));
			await("Ala potwierdzona", () -> Boolean.TRUE.equals(p[1].peer(p[0]).verified));
		}
	}

	@SuppressWarnings("unchecked")
	@Test
	void randomFramesNeverBreakAnything() throws Exception {
		try (TestWorld w = new TestWorld()) {
			Player[] p = w.start("Ala", "Bob");
			connected(p[0], p[1]);
			PeerManager net = p[0].net;
			Random r = new Random(11);
			InetSocketAddress udp = new InetSocketAddress("127.0.0.1", 9);
			for (int i = 0; i < 30_000; i++) {
				byte[] d = new byte[r.nextInt(200)];
				r.nextBytes(d);
				if (d.length > 3 && r.nextInt(3) > 0) {
					d[0] = PeerManager.MAGIC;
					d[1] = PeerManager.VERSION;
					d[2] = r.nextBoolean() ? PeerManager.T_HELLO : PeerManager.T_SEALED;
				}
				InetSocketAddress from = r.nextBoolean() ? udp : null;
				assertDoesNotThrow(() -> net.handleFrame(d, d.length, from));
			}
			Field f = PeerManager.class.getDeclaredField("pendingSealed");
			f.setAccessible(true);
			assertTrue(((Map<Long, ?>) f.get(net)).size() <= 64, "śmieci nie zapychają pamięci");
			assertEquals(1, net.peers().size(), "żaden fałszywy gracz się nie pojawił");
			p[1].voice.joinGroup("dalej-dziala", "", true);
			await("połączenie dalej działa", () -> p[0].peer(p[1]).groupId != null);
		}
	}

	@Test
	void forgedHelloFromPlayerNotOnTabIsIgnored() throws Exception {
		try (TestWorld w = new TestWorld()) {
			Player[] p = w.start("Ala", "Bob");
			connected(p[0], p[1]);
			UUID stranger = UUID.randomUUID();
			ByteBuffer b = ByteBuffer.allocate(3 + 8 + 16 + 32 + 2 + 5);
			b.put(PeerManager.MAGIC).put(PeerManager.VERSION).put(PeerManager.T_HELLO);
			b.putLong(12345).putLong(stranger.getMostSignificantBits()).putLong(stranger.getLeastSignificantBits());
			b.put(Crypto.rawPublic(Crypto.newKeyPair().getPublic())).put((byte) 0).put((byte) 5).put("Obcy!".getBytes());
			p[0].net.handleFrame(b.array(), b.capacity(), null);
			Thread.sleep(500);
			assertNull(p[0].net.peer(stranger));
			assertEquals(1, p[0].net.peers().size());
		}
	}

	@Test
	void topicsAreDeterministicAndPrivate() {
		Set<String> seen = new HashSet<>();
		for (int i = 0; i < 10_000; i++) {
			UUID u = UUID.randomUUID();
			String t = PeerManager.topicFor(u);
			assertEquals(t, PeerManager.topicFor(u));
			assertTrue(t.matches("gadacz/v1/[0-9a-f]{32}"), t);
			assertFalse(t.contains(u.toString()), "temat nie zdradza UUID");
			assertTrue(seen.add(t));
		}
	}

	@Test
	void authServerIdLooksLikeMojangHash() {
		byte[] k1 = new byte[32];
		byte[] k2 = new byte[32];
		k2[31] = 1;
		String a = PeerManager.authServerId(k1);
		assertTrue(a.matches("[0-9a-f]{40}"));
		assertNotEquals(a, PeerManager.authServerId(k2));
	}

	@Test
	void playerChurn() throws Exception {
		try (TestWorld w = new TestWorld()) {
			Player[] p = w.start("Stały1", "Stały2", "Wraca");
			allConnected(p);
			UUID id = p[2].id;
			Player current = p[2];
			for (int round = 0; round < 3; round++) {
				current.stop();
				await("usunięty (runda " + round + ")", () -> p[0].net.peer(id) == null && p[1].net.peer(id) == null);
				current = w.add(id, "Wraca");
				w.syncTab();
				current.start();
				connected(p[0], current);
				connected(p[1], current);
			}
			connected(p[0], p[1]);
		}
	}
}
