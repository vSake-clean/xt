package pl.vsake.gadacz;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import pl.vsake.gadacz.net.PeerManager;

/** Ustawienia gracza, zapisywane w config/gadacz.json. */
public final class Config {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public boolean pushToTalk = true;
	public boolean micMuted = false;
	public boolean deafened = false;
	public boolean doNotDisturb = false;

	public float masterVolume = 1f;
	public float proximityVolume = 1f;
	public float groupVolume = 1f;
	public float privateVolume = 1f;
	public float micGain = 1f;
	/** Próg bramki szumów w dB (-100 = wyłączona). */
	public float noiseGateDb = -50f;

	public String micDevice = "";
	public String speakerDevice = "";

	/** Wskaźnik na ekranie (HUD). */
	public boolean hudEnabled = true;
	/** Róg HUD: 0 = lewy górny, 1 = prawy górny, 2 = lewy dolny, 3 = prawy dolny. */
	public int hudCorner = 0;
	/** Pokazuj na HUD, kto teraz mówi. */
	public boolean hudShowSpeakers = true;

	public float whisperRange = 8f;
	public float normalRange = 32f;
	public float shoutRange = 64f;

	public ConcurrentHashMap<String, Float> playerVolume = new ConcurrentHashMap<>();
	public ConcurrentHashMap<String, Boolean> mutedPlayers = new ConcurrentHashMap<>();

	/** Darmowe publiczne brokery MQTT: host:port:tls */
	public List<String> brokers = new ArrayList<>(List.of(
			"broker.emqx.io:8883:tls",
			"broker.hivemq.com:8883:tls",
			"test.mosquitto.org:8886:tls"));
	/** Darmowe publiczne serwery STUN. */
	public List<String> stunServers = new ArrayList<>(List.of(
			"stun.l.google.com:19302",
			"stun1.l.google.com:19302",
			"stun.cloudflare.com:3478"));
	/** 0 = losowy port UDP. */
	public int udpPort = 0;

	private transient Path file;

	public static Config load(Path file) {
		Config c = null;
		if (Files.exists(file)) {
			try {
				c = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Config.class);
			} catch (IOException | RuntimeException e) {
				c = null;
			}
		}
		if (c == null) c = new Config();
		if (c.playerVolume == null) c.playerVolume = new ConcurrentHashMap<>();
		if (c.mutedPlayers == null) c.mutedPlayers = new ConcurrentHashMap<>();
		if (c.brokers == null || c.brokers.isEmpty()) c.brokers = new Config().brokers;
		if (c.stunServers == null) c.stunServers = new Config().stunServers;
		if (c.micDevice == null) c.micDevice = "";
		if (c.speakerDevice == null) c.speakerDevice = "";
		c.hudCorner = Math.floorMod(c.hudCorner, 4);
		c.masterVolume = clamp(c.masterVolume, 0, 2, 1);
		c.proximityVolume = clamp(c.proximityVolume, 0, 2, 1);
		c.groupVolume = clamp(c.groupVolume, 0, 2, 1);
		c.privateVolume = clamp(c.privateVolume, 0, 2, 1);
		c.micGain = clamp(c.micGain, 0, 4, 1);
		c.noiseGateDb = clamp(c.noiseGateDb, -100, 0, -50);
		c.playerVolume.replaceAll((k, v) -> v == null ? 1f : clamp(v, 0, 2, 1));
		c.mutedPlayers.values().removeIf(v -> v == null);
		if (!(c.whisperRange > 0)) c.whisperRange = 8f;
		if (!(c.normalRange > 0)) c.normalRange = 32f;
		if (!(c.shoutRange > 0)) c.shoutRange = 64f;
		c.file = file;
		c.save();
		return c;
	}

	private static float clamp(float v, float lo, float hi, float def) {
		return Float.isNaN(v) ? def : Math.max(lo, Math.min(hi, v));
	}

	public void save() {
		if (file == null) return;
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, GSON.toJson(this), StandardCharsets.UTF_8);
		} catch (IOException ignored) {
		}
	}

	public float volumeOf(UUID id) {
		return playerVolume.getOrDefault(id.toString(), 1f);
	}

	public boolean isMuted(UUID id) {
		return mutedPlayers.getOrDefault(id.toString(), false);
	}

	public List<PeerManager.Broker> parsedBrokers() {
		List<PeerManager.Broker> out = new ArrayList<>();
		for (String s : brokers) {
			String[] p = s.split(":");
			try {
				out.add(new PeerManager.Broker(p[0], Integer.parseInt(p[1]), p.length > 2 && p[2].equalsIgnoreCase("tls")));
			} catch (RuntimeException ignored) {
			}
		}
		return out;
	}
}
