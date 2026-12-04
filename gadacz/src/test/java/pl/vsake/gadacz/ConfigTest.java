package pl.vsake.gadacz;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import pl.vsake.gadacz.net.PeerManager;

class ConfigTest {
	@TempDir
	Path dir;

	private Config loadJson(String json) throws Exception {
		Path f = dir.resolve("gadacz.json");
		Files.writeString(f, json, StandardCharsets.UTF_8);
		return Config.load(f);
	}

	private static void assertDefaults(Config c) {
		Config d = new Config();
		assertEquals(d.pushToTalk, c.pushToTalk);
		assertEquals(d.masterVolume, c.masterVolume);
		assertEquals(d.noiseGateDb, c.noiseGateDb);
		assertEquals(d.brokers, c.brokers);
		assertEquals(d.stunServers, c.stunServers);
		assertEquals(d.hudCorner, c.hudCorner);
		assertTrue(c.hudEnabled);
	}

	@Test
	void missingFileGivesDefaultsAndCreatesIt() {
		Path f = dir.resolve("sub/dir/gadacz.json");
		Config c = Config.load(f);
		assertDefaults(c);
		assertTrue(Files.exists(f), "plik zapisany");
	}

	@Test
	void roundTrip() {
		Path f = dir.resolve("gadacz.json");
		Config c = Config.load(f);
		UUID u = UUID.randomUUID();
		c.pushToTalk = false;
		c.masterVolume = 1.5f;
		c.noiseGateDb = -33f;
		c.hudCorner = 2;
		c.hudShowSpeakers = false;
		c.micDevice = "Mikrofon (Realtek) – żółw 🎤";
		c.playerVolume.put(u.toString(), 0.25f);
		c.mutedPlayers.put(u.toString(), true);
		c.save();
		Config d = Config.load(f);
		assertFalse(d.pushToTalk);
		assertEquals(1.5f, d.masterVolume);
		assertEquals(-33f, d.noiseGateDb);
		assertEquals(2, d.hudCorner);
		assertFalse(d.hudShowSpeakers);
		assertEquals(c.micDevice, d.micDevice);
		assertEquals(0.25f, d.volumeOf(u));
		assertTrue(d.isMuted(u));
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "{", "nie json", "[1,2,3]", "{\"masterVolume\": \"głośno\"}", "{\"brokers\": 5}", "\u0000\u0001"})
	void corruptFileGivesDefaults(String json) throws Exception {
		assertDefaults(loadJson(json));
	}

	@Test
	void partialFileKeepsOtherDefaults() throws Exception {
		Config c = loadJson("{\"masterVolume\": 0.5, \"pushToTalk\": false}");
		assertEquals(0.5f, c.masterVolume);
		assertFalse(c.pushToTalk);
		assertEquals(new Config().brokers, c.brokers);
		assertEquals(1f, c.groupVolume);
		assertNotNull(c.playerVolume);
	}

	@Test
	void outOfRangeValuesAreClamped() throws Exception {
		Config c = loadJson("{\"masterVolume\": 99, \"groupVolume\": -1, \"micGain\": 50, \"noiseGateDb\": 20,"
				+ " \"hudCorner\": -1, \"whisperRange\": -3, \"normalRange\": 0, \"shoutRange\": 100,"
				+ " \"playerVolume\": {\"x\": 7}}");
		assertEquals(2f, c.masterVolume);
		assertEquals(0f, c.groupVolume);
		assertEquals(4f, c.micGain);
		assertEquals(0f, c.noiseGateDb);
		assertEquals(3, c.hudCorner);
		assertEquals(8f, c.whisperRange);
		assertEquals(32f, c.normalRange);
		assertEquals(100f, c.shoutRange);
		assertEquals(2f, c.playerVolume.get("x"));
	}

	@Test
	void nanFallsBackToDefault() throws Exception {
		Config c = loadJson("{\"masterVolume\": NaN, \"noiseGateDb\": NaN}");
		assertEquals(1f, c.masterVolume, "NaN nie może wyciszyć wszystkiego");
		assertEquals(-50f, c.noiseGateDb);
	}

	@Test
	void nullsAndEmptyListsAreRepaired() throws Exception {
		Config c = loadJson("{\"brokers\": [], \"stunServers\": null, \"playerVolume\": null, \"mutedPlayers\": null, \"micDevice\": null}");
		assertEquals(new Config().brokers, c.brokers);
		assertNotNull(c.stunServers);
		assertNotNull(c.playerVolume);
		assertNotNull(c.mutedPlayers);
		assertEquals("", c.micDevice);
	}

	@Test
	void unknownFieldsAreIgnored() throws Exception {
		Config c = loadJson("{\"cosNowego\": 1, \"masterVolume\": 0.7}");
		assertEquals(0.7f, c.masterVolume, 1e-6);
	}

	@Test
	void parsedBrokersSkipsGarbage() {
		Config c = new Config();
		c.brokers = List.of("a.example:8883:tls", "b.example:1883", "zly", "c.example:abc", "d.example:8886:TLS", "", ":5");
		List<PeerManager.Broker> b = c.parsedBrokers();
		assertEquals(4, b.size());
		assertEquals(new PeerManager.Broker("a.example", 8883, true), b.get(0));
		assertEquals(new PeerManager.Broker("b.example", 1883, false), b.get(1));
		assertEquals(new PeerManager.Broker("d.example", 8886, true), b.get(2));
		assertEquals(new PeerManager.Broker("", 5, false), b.get(3));
	}

	@Test
	void defaultBrokersAreAllTlsAndDistinct() {
		List<PeerManager.Broker> b = new Config().parsedBrokers();
		assertTrue(b.size() >= 3, "kilka darmowych brokerów na zapas");
		assertTrue(b.stream().allMatch(PeerManager.Broker::tls), "tylko szyfrowane");
		assertEquals(b.size(), b.stream().map(PeerManager.Broker::host).distinct().count());
	}

	@Test
	void perPlayerDefaults() {
		Config c = new Config();
		UUID u = UUID.randomUUID();
		assertEquals(1f, c.volumeOf(u));
		assertFalse(c.isMuted(u));
	}
}
