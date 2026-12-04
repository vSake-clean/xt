package pl.vsake.gadacz;

import static org.junit.jupiter.api.Assertions.*;
import static pl.vsake.gadacz.TestWorld.allConnected;
import static pl.vsake.gadacz.TestWorld.await;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.ByteBuffer;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pl.vsake.gadacz.TestWorld.Player;
import pl.vsake.gadacz.net.Peer;

/** Logika rozmów, grup i głośności na wirtualnych graczach. */
class VoiceLogicTest {
	private TestWorld w;

	@BeforeEach
	void setUp() throws Exception {
		w = new TestWorld();
	}

	@AfterEach
	void tearDown() throws Exception {
		w.close();
	}

	private Player[] start(String... names) throws Exception {
		Player[] ps = w.start(names);
		allConnected(ps);
		return ps;
	}

	private static void inCall(Player a, Player b) throws Exception {
		a.voice.call(b.name);
		await(b + " dzwoni", () -> a.id.equals(b.voice.incomingInvite()));
		b.voice.accept();
		try {
			await("rozmowa " + a + "–" + b, () -> b.id.equals(a.voice.callPartner()) && a.id.equals(b.voice.callPartner()));
		} catch (AssertionError e) {
			throw new AssertionError(e.getMessage() + " | " + a + ": partner=" + a.voice.callPartner() + " out=" + a.voice.outgoingInvite()
					+ " msgs=" + a.messages + " | " + b + ": partner=" + b.voice.callPartner() + " msgs=" + b.messages
					+ " link=" + a.peer(b).link() + "/" + b.peer(a).link());
		}
	}

	private static boolean said(Player p, String fragment) {
		return p.messages.stream().anyMatch(m -> m.contains(fragment));
	}

	private static byte[] audio(byte kind, byte flags) {
		return ByteBuffer.allocate(6 + 10).put(kind).put(flags).putInt(1).put(new byte[10]).array();
	}

	private static byte[] state(long version, String group, boolean dnd, UUID call) throws Exception {
		ByteArrayOutputStream bo = new ByteArrayOutputStream();
		DataOutputStream o = new DataOutputStream(bo);
		o.writeLong(version);
		o.writeBoolean(group != null);
		if (group != null) {
			o.write(Voice.groupIdFor(group, ""));
			o.writeUTF(group);
		}
		o.writeBoolean(dnd);
		o.writeBoolean(call != null);
		if (call != null) {
			o.writeLong(call.getMostSignificantBits());
			o.writeLong(call.getLeastSignificantBits());
		}
		return bo.toByteArray();
	}

	// ------------------------------------------------------------------ rozmowy prywatne

	@Test
	void callAndAccept() throws Exception {
		Player[] p = start("Ala", "Bob");
		inCall(p[0], p[1]);
		assertTrue(p[0].sounds.contains(Voice.Sound.RING));
		assertTrue(p[0].sounds.contains(Voice.Sound.CONNECT));
		assertTrue(p[1].messages.contains("INVITE Ala"));
		await("stan rozmowy dotarł", () -> p[1].id.equals(p[1].peer(p[0]).callPartner) && p[0].id.equals(p[0].peer(p[1]).callPartner));
	}

	@Test
	void busyPlayerDeclinesAutomatically() throws Exception {
		Player[] p = start("Ala", "Bob", "Cezary");
		inCall(p[0], p[1]);
		p[2].voice.call("Ala");
		await("info o zajętości", () -> said(p[2], "w innej rozmowie"));
		assertNull(p[2].voice.outgoingInvite());
		assertNull(p[0].voice.incomingInvite(), "Ala nie słyszy dzwonka");
		assertEquals(p[1].id, p[0].voice.callPartner());
	}

	@Test
	void bothCallingEachOtherConnects() throws Exception {
		Player[] p = start("Ala", "Bob");
		p[0].voice.call("Bob");
		p[1].voice.call("Ala");
		await("połączeni", () -> p[1].id.equals(p[0].voice.callPartner()) && p[0].id.equals(p[1].voice.callPartner()));
		Thread.sleep(500);
		assertEquals(p[1].id, p[0].voice.callPartner(), "nic się nie rozłączyło");
		assertEquals(p[0].id, p[1].voice.callPartner());
	}

	@Test
	void declineReachesCaller() throws Exception {
		Player[] p = start("Ala", "Bob");
		p[0].voice.call("Bob");
		await("dzwoni", () -> p[1].voice.incomingInvite() != null);
		p[1].voice.decline();
		await("odrzucone", () -> said(p[0], "odrzucił"));
		assertNull(p[0].voice.outgoingInvite());
		assertNull(p[1].voice.incomingInvite());
	}

	@Test
	void cancellingStopsRingingOnTheOtherSide() throws Exception {
		Player[] p = start("Ala", "Bob");
		p[0].voice.call("Bob");
		await("dzwoni", () -> p[1].voice.incomingInvite() != null);
		p[0].voice.hangup();
		assertTrue(said(p[0], "Anulowano"));
		await("u Boba przestało dzwonić", () -> p[1].voice.incomingInvite() == null);
	}

	@Test
	void lateAcceptAfterCancelDoesNotLeaveHalfCall() throws Exception {
		Player[] p = start("Ala", "Bob");
		p[0].useFakeClock();
		p[0].voice.call("Bob");
		await("dzwoni", () -> p[1].voice.incomingInvite() != null);
		p[0].time.addAndGet(31_000);
		p[0].voice.tick(); // u Ali wygasło, Bob jeszcze widzi dzwonek
		p[1].voice.accept();
		await("Bob nie wisi w pół-rozmowie", () -> p[1].voice.callPartner() == null);
		assertNull(p[0].voice.callPartner());
	}

	@Test
	void invitesExpireAfter30Seconds() throws Exception {
		Player[] p = start("Ala", "Bob");
		p[0].useFakeClock();
		p[1].useFakeClock();
		p[0].voice.call("Bob");
		await("dzwoni", () -> p[1].voice.incomingInvite() != null);
		p[0].time.addAndGet(29_000);
		p[1].time.addAndGet(29_000);
		p[0].voice.tick();
		p[1].voice.tick();
		assertNotNull(p[0].voice.outgoingInvite(), "29 s – jeszcze dzwoni");
		assertNotNull(p[1].voice.incomingInvite());
		p[0].time.addAndGet(2_000);
		p[1].time.addAndGet(2_000);
		p[0].voice.tick();
		p[1].voice.tick();
		assertNull(p[0].voice.outgoingInvite());
		assertNull(p[1].voice.incomingInvite());
		assertTrue(said(p[0], "Nikt nie odebrał"));
	}

	@Test
	void partnerHangupEndsCallForBoth() throws Exception {
		Player[] p = start("Ala", "Bob");
		inCall(p[0], p[1]);
		p[1].voice.hangup();
		await("koniec u Ali", () -> p[0].voice.callPartner() == null && said(p[0], "zakończył rozmowę"));
		assertNull(p[1].voice.callPartner());
		await("dźwięk", () -> p[0].sounds.contains(Voice.Sound.HANGUP));
	}

	@Test
	void joiningGroupEndsCall() throws Exception {
		Player[] p = start("Ala", "Bob");
		inCall(p[0], p[1]);
		p[0].voice.joinGroup("ekipa", "", true);
		assertNull(p[0].voice.callPartner());
		await("Bob też kończy", () -> p[1].voice.callPartner() == null);
	}

	@Test
	void partnerQuittingEndsCall() throws Exception {
		Player[] p = start("Ala", "Bob");
		inCall(p[0], p[1]);
		p[1].stop();
		await("koniec rozmowy po wyjściu", () -> p[0].voice.callPartner() == null && said(p[0], "rozłączył się"));
	}

	@Test
	void staleStateRightAfterAcceptDoesNotEndCall() throws Exception {
		Player[] p = start("Ala", "Bob");
		inCall(p[0], p[1]);
		Peer bob = p[0].peer(p[1]);
		// stary pakiet stanu („nie rozmawiam”) dochodzi wolniejszą drogą tuż po odebraniu
		p[0].voice.onPacket(bob, Voice.P_STATE, ByteBuffer.wrap(state(Long.MAX_VALUE - 10, null, false, null)));
		p[0].voice.tick();
		assertEquals(p[1].id, p[0].voice.callPartner(), "świeża rozmowa trwa");
	}

	@Test
	void safetyNetEndsCallWhenPartnerLongClaimsOtherwise() throws Exception {
		Player[] p = start("Ala", "Bob");
		p[0].useFakeClock();
		inCall(p[0], p[1]);
		Peer bob = p[0].peer(p[1]);
		p[0].voice.onPacket(bob, Voice.P_STATE, ByteBuffer.wrap(state(Long.MAX_VALUE - 10, null, false, null)));
		p[0].voice.tick();
		assertNotNull(p[0].voice.callPartner(), "w okresie ochronnym – czekamy");
		p[0].time.addAndGet(Voice.CALL_GRACE_MS + 1000);
		p[0].voice.tick();
		assertNull(p[0].voice.callPartner(), "po okresie ochronnym – kończymy");
	}

	@Test
	void consistentCallSurvivesTicks() throws Exception {
		Player[] p = start("Ala", "Bob");
		p[0].useFakeClock();
		inCall(p[0], p[1]);
		await("stan Boba z rozmową", () -> p[0].id.equals(p[0].peer(p[1]).callPartner));
		for (int i = 0; i < 20; i++) {
			p[0].time.addAndGet(1000);
			p[0].voice.tick();
		}
		assertEquals(p[1].id, p[0].voice.callPartner(), "zgodna rozmowa trwa dowolnie długo");
	}

	@Test
	void callChecksAndMessages() throws Exception {
		Player[] p = start("Ala", "Bob");
		p[0].voice.call("Nikt");
		assertTrue(said(p[0], "nie ma moda"));
		p[0].voice.accept();
		assertTrue(said(p[0], "Nikt teraz nie dzwoni"));
		p[0].messages.clear();
		p[0].voice.decline();
		assertTrue(said(p[0], "Nikt teraz nie dzwoni"));
		p[0].voice.hangup();
		assertTrue(said(p[0], "Nie jesteś w rozmowie"));
		p[0].voice.leaveGroup();
		assertTrue(said(p[0], "Nie jesteś w żadnej grupie"));
		p[0].voice.call("bob"); // wielkość liter bez znaczenia
		await("dzwoni mimo małej litery", () -> p[1].voice.incomingInvite() != null);
	}

	@Test
	void alreadyInCallMessage() throws Exception {
		Player[] p = start("Ala", "Bob");
		inCall(p[0], p[1]);
		p[0].voice.call("Bob");
		assertTrue(said(p[0], "Już rozmawiasz"));
	}

	@Test
	void doNotDisturbBlocksLocallyOnceKnown() throws Exception {
		Player[] p = start("Ala", "Bob");
		p[1].voice.setDoNotDisturb(true);
		await("Ala wie o DND", () -> p[0].peer(p[1]).dnd);
		p[0].voice.call("Bob");
		assertTrue(said(p[0], "nie przeszkadzać"));
		Thread.sleep(300);
		assertNull(p[1].voice.incomingInvite());
		p[1].voice.setDoNotDisturb(false);
		await("Ala wie o końcu DND", () -> !p[0].peer(p[1]).dnd);
		p[0].voice.call("Bob");
		await("teraz dzwoni", () -> p[1].voice.incomingInvite() != null);
	}

	// ------------------------------------------------------------------ grupy

	@Test
	void groupJoinAndLeaveAreAnnounced() throws Exception {
		Player[] p = start("Ala", "Bob");
		p[0].voice.joinGroup("ekipa", "", true);
		await("stan Ali", () -> p[1].peer(p[0]).groupId != null);
		p[1].voice.joinGroup("ekipa", "", false);
		assertTrue(said(p[1], "W grupie: 1"));
		await("Ala widzi Boba", () -> said(p[0], "Bob dołączył"));
		assertTrue(p[0].sounds.contains(Voice.Sound.JOIN));
		assertEquals(1, p[0].voice.groupMembers().size());
		p[1].voice.leaveGroup();
		await("Ala widzi wyjście", () -> said(p[0], "Bob opuścił"));
		assertEquals(0, p[0].voice.groupMembers().size());
		assertNull(p[1].voice.groupName());
	}

	@Test
	void passwordSeparatesGroupsAndNameIgnoresCase() throws Exception {
		Player[] p = start("Ala", "Bob", "Cezary");
		p[0].voice.joinGroup("Ekipa", "tajne", true);
		p[1].voice.joinGroup("EKIPA", "tajne", false);
		p[2].voice.joinGroup("ekipa", "inne", false);
		await("stany", () -> p[0].peer(p[1]).groupId != null && p[0].peer(p[2]).groupId != null);
		await("Ala i Bob razem", () -> p[0].voice.groupMembers().size() == 1);
		assertTrue(p[0].voice.inMyGroup(p[0].peer(p[1])));
		assertFalse(p[0].voice.inMyGroup(p[0].peer(p[2])), "złe hasło = inna grupa");
	}

	@Test
	void groupNameWithPolishLettersAndEmoji() throws Exception {
		Player[] p = start("Ala", "Bob");
		String name = "Żółta Ekipa 🎮 zażółć";
		p[0].voice.joinGroup(name, "", true);
		await("nazwa dotarła", () -> name.equals(p[1].peer(p[0]).groupName));
	}

	// ------------------------------------------------------------------ głośność i filtrowanie

	@Test
	void gainsPerKindAndPerPlayer() throws Exception {
		Player[] p = start("Ala", "Bob");
		Voice v = p[0].voice;
		UUID bob = p[1].id;
		float[] lr = new float[2];
		p[0].config.playerVolume.put(bob.toString(), 0.5f);
		p[0].config.groupVolume = 0.8f;
		assertTrue(v.gain(bob, Voice.KIND_GROUP, (byte) 0, lr));
		assertEquals(0.4f, lr[0], 1e-6);
		assertEquals(0.4f, lr[1], 1e-6);
		assertFalse(v.gain(bob, Voice.KIND_PRIVATE, (byte) 0, lr), "prywatnie tylko od partnera");

		w.move(p[1], 0, 64, 10);
		p[0].config.playerVolume.put(bob.toString(), 1f);
		assertTrue(v.gain(bob, Voice.KIND_PROXIMITY, (byte) 0, lr));
		float full = lr[0];
		p[0].config.proximityVolume = 0.5f;
		assertTrue(v.gain(bob, Voice.KIND_PROXIMITY, (byte) 0, lr));
		assertEquals(full / 2, lr[0], 1e-6, "suwak bliskości");
		assertFalse(v.gain(bob, Voice.KIND_PROXIMITY, Voice.FLAG_WHISPER, lr), "szept nie sięga 10 bloków");
		w.move(p[1], 0, 64, 50);
		assertFalse(v.gain(bob, Voice.KIND_PROXIMITY, (byte) 0, lr), "normalnie nie sięga 50");
		assertTrue(v.gain(bob, Voice.KIND_PROXIMITY, Voice.FLAG_SHOUT, lr), "krzyk sięga 50");

		p[0].config.mutedPlayers.put(bob.toString(), true);
		assertFalse(v.gain(bob, Voice.KIND_GROUP, (byte) 0, lr), "wyciszony nigdy");
		assertFalse(v.gain(bob, Voice.KIND_PROXIMITY, Voice.FLAG_SHOUT, lr));
		assertFalse(v.gain(UUID.randomUUID(), Voice.KIND_PROXIMITY, (byte) 0, lr), "nieznana pozycja");
	}

	@Test
	void rangesFollowFlags() throws Exception {
		Player[] p = start("Ala");
		Voice v = p[0].voice;
		assertEquals(32, v.rangeFor((byte) 0));
		assertEquals(8, v.rangeFor(Voice.FLAG_WHISPER));
		assertEquals(64, v.rangeFor(Voice.FLAG_SHOUT));
		assertEquals(64, v.rangeFor((byte) (Voice.FLAG_SHOUT | Voice.FLAG_WHISPER)), "krzyk wygrywa");
	}

	@Test
	void incomingAudioIsFilteredByKind() throws Exception {
		Player[] p = start("Ala", "Bob", "Cezary");
		Peer bob = p[0].peer(p[1]);
		Peer cez = p[0].peer(p[2]);
		Voice v = p[0].voice;
		v.onPacket(bob, Voice.P_AUDIO, ByteBuffer.wrap(audio(Voice.KIND_PRIVATE, (byte) 0)));
		v.onPacket(bob, Voice.P_AUDIO, ByteBuffer.wrap(audio(Voice.KIND_GROUP, (byte) 0)));
		v.onPacket(bob, Voice.P_AUDIO, ByteBuffer.wrap(new byte[6]));
		assertFalse(p[0].hears(p[1]), "prywatne/grupowe bez rozmowy/grupy – odrzucone");
		v.onPacket(bob, Voice.P_AUDIO, ByteBuffer.wrap(audio(Voice.KIND_PROXIMITY, (byte) 0)));
		assertTrue(p[0].hears(p[1]));
		p[0].config.mutedPlayers.put(p[2].id.toString(), true);
		v.onPacket(cez, Voice.P_AUDIO, ByteBuffer.wrap(audio(Voice.KIND_PROXIMITY, (byte) 0)));
		assertFalse(p[0].hears(p[2]), "wyciszony – odrzucony od razu");
	}

	@Test
	void olderStateIsIgnored() throws Exception {
		Player[] p = start("Ala", "Bob");
		Peer bob = p[0].peer(p[1]);
		await("pierwszy stan", () -> bob.stateVersion > 0);
		long v = bob.stateVersion;
		p[0].voice.onPacket(bob, Voice.P_STATE, ByteBuffer.wrap(state(v, "stara", false, null)));
		assertNull(bob.groupId, "ta sama wersja – ignor");
		p[0].voice.onPacket(bob, Voice.P_STATE, ByteBuffer.wrap(state(v + 100, "nowa", true, null)));
		assertEquals("nowa", bob.groupName);
		assertTrue(bob.dnd);
		p[0].voice.onPacket(bob, Voice.P_STATE, ByteBuffer.wrap(state(v + 50, null, false, null)));
		assertEquals("nowa", bob.groupName, "starszy stan nie nadpisuje nowszego");
		assertTrue(bob.dnd);
	}

	@Test
	void garbagePacketsNeverThrow() throws Exception {
		Player[] p = start("Ala", "Bob");
		Peer bob = p[0].peer(p[1]);
		Random r = new Random(3);
		byte[] good = state(1L << 40, "grupa", true, UUID.randomUUID());
		for (int len = 0; len < good.length; len++) {
			byte[] cut = java.util.Arrays.copyOf(good, len);
			if (cut.length > 0) cut[0] = 0x7F; // zawsze „nowsza” wersja
			assertDoesNotThrow(() -> p[0].voice.onPacket(bob, Voice.P_STATE, ByteBuffer.wrap(cut)));
		}
		for (int i = 0; i < 5000; i++) {
			byte[] d = new byte[r.nextInt(64)];
			r.nextBytes(d);
			byte type = (byte) (Voice.P_AUDIO + r.nextInt(8));
			assertDoesNotThrow(() -> p[0].voice.onPacket(bob, type, ByteBuffer.wrap(d)));
		}
	}
}
