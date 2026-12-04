package pl.vsake.gadacz.gui;

import static org.junit.jupiter.api.Assertions.*;
import static pl.vsake.gadacz.TestWorld.allConnected;
import static pl.vsake.gadacz.TestWorld.await;

import java.nio.ByteBuffer;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pl.vsake.gadacz.TestWorld;
import pl.vsake.gadacz.TestWorld.Player;
import pl.vsake.gadacz.Voice;

/** Co pokazuje wskaźnik na ekranie w różnych sytuacjach. */
class HudLinesTest {
	private TestWorld w;
	private Player[] p;

	@BeforeEach
	void setUp() throws Exception {
		w = new TestWorld();
		p = w.start("Ala", "Bob", "Cezary", "Dorota", "Eryk", "Franek", "Gosia");
		allConnected(p);
	}

	@AfterEach
	void tearDown() throws Exception {
		w.close();
	}

	private List<Hud.Line> lines() {
		return Hud.lines(p[0].voice, p[0].config, 0);
	}

	private List<String> texts() {
		return lines().stream().map(Hud.Line::text).toList();
	}

	private void speak(Player who) {
		byte[] a = ByteBuffer.allocate(16).put(Voice.KIND_PROXIMITY).put((byte) 0).putInt(1).array();
		p[0].voice.onPacket(p[0].peer(who), Voice.P_AUDIO, ByteBuffer.wrap(a));
	}

	@Test
	void idlePushToTalkShowsNothing() {
		assertEquals(List.of(), texts());
	}

	@Test
	void voiceActivationIsShown() {
		p[0].config.pushToTalk = false;
		assertEquals(List.of("Aktywacja głosem"), texts());
	}

	@Test
	void mutedAndDeafenedTakePriority() {
		p[0].config.micMuted = true;
		assertEquals("Mikrofon wyciszony", texts().get(0));
		assertEquals(Theme.BAD, lines().get(0).color());
		p[0].config.deafened = true;
		assertEquals("Wyciszony całkowicie", texts().get(0));
		assertEquals(Theme.ICON_DEAF, lines().get(0).icon());
	}

	@Test
	void missingMicIsAWarning() {
		p[0].audio.micError = "brak urządzenia";
		assertEquals("Brak mikrofonu", texts().get(0));
		assertEquals(Theme.WARN, lines().get(0).color());
	}

	@Test
	void talkingShowsWhere() throws Exception {
		p[0].audio.transmitting = true;
		assertEquals("Mówisz", texts().get(0));
		p[0].voice.micFlags = Voice.FLAG_SHOUT;
		assertEquals("Mówisz · krzyk", texts().get(0));
		p[0].voice.micFlags = Voice.FLAG_WHISPER;
		assertEquals("Mówisz · szept", texts().get(0));
		p[0].voice.joinGroup("ekipa", "", true);
		assertEquals("Mówisz · grupa", texts().get(0));
		assertEquals("Grupa: ekipa (1)", texts().get(1));
	}

	@Test
	void groupCountIncludesMembers() throws Exception {
		p[0].voice.joinGroup("ekipa", "", true);
		p[1].voice.joinGroup("ekipa", "", false);
		p[2].voice.joinGroup("ekipa", "", false);
		await("licznik grupy", () -> texts().contains("Grupa: ekipa (3)"));
	}

	@Test
	void callInviteAndOutgoing() throws Exception {
		p[1].voice.call("Ala");
		await("dzwonek", () -> p[0].voice.incomingInvite() != null);
		assertTrue(texts().contains("Bob dzwoni! (B → Grupa)"));
		assertNotEquals(Hud.lines(p[0].voice, p[0].config, 0).get(0).color(), Hud.lines(p[0].voice, p[0].config, 500).get(0).color(), "miga");
		p[0].voice.decline();
		p[0].voice.call("Cezary");
		assertTrue(texts().contains("Dzwonię do Cezary…"));
	}

	@Test
	void inCallShowsPartner() throws Exception {
		p[0].voice.call("Bob");
		await("dzwoni", () -> p[1].voice.incomingInvite() != null);
		p[1].voice.accept();
		await("rozmowa", () -> p[0].voice.callPartner() != null);
		assertTrue(texts().contains("Rozmowa: Bob"));
	}

	@Test
	void doNotDisturbIsShown() {
		p[0].config.doNotDisturb = true;
		assertTrue(texts().contains("Nie przeszkadzać"));
	}

	@Test
	void speakersListedWithFacesMaxFiveAndNotMuted() {
		for (int i = 1; i < p.length; i++) speak(p[i]);
		List<Hud.Line> l = lines();
		long faces = l.stream().filter(x -> x.face() != null).count();
		assertEquals(5, faces, "najwyżej 5 mówiących");
		p[0].config.mutedPlayers.put(p[1].id.toString(), true);
		assertTrue(lines().stream().noneMatch(x -> "Bob".equals(x.text())), "wyciszonych nie pokazujemy");
		p[0].config.hudShowSpeakers = false;
		assertTrue(lines().stream().noneMatch(x -> x.face() != null), "opcja wyłączona");
	}
}
