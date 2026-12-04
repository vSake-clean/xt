package pl.vsake.gadacz;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pl.vsake.gadacz.audio.AudioEngine;
import pl.vsake.gadacz.gui.Hud;
import pl.vsake.gadacz.gui.GadaczScreen;
import pl.vsake.gadacz.net.Peer;
import pl.vsake.gadacz.net.PeerManager;

/** Wejście moda (tylko klient). Serwer nic nie musi mieć. */
public final class GadaczClient implements ClientModInitializer, Voice.Game {
	public static final String MOD_ID = "gadacz";
	private static final Logger LOG = LoggerFactory.getLogger(MOD_ID);
	private static GadaczClient instance;

	private Config config;
	private Voice voice;
	private PeerManager net;
	private AudioEngine audio;

	private KeyMapping keyTalk;
	private KeyMapping keyShout;
	private KeyMapping keyMenu;
	private KeyMapping keyPlayers;
	private KeyMapping keyMute;

	// Migawki stanu świata dla wątków sieci i dźwięku
	private volatile UUID selfId = new UUID(0, 0);
	private volatile String selfName = "";
	private volatile Set<UUID> online = Set.of();
	private volatile Map<UUID, String> names = Map.of();
	private final Map<UUID, double[]> positions = new ConcurrentHashMap<>();
	private volatile double[] listener;

	public static GadaczClient get() {
		return instance;
	}

	@Override
	public void onInitializeClient() {
		instance = this;
		config = Config.load(FabricLoader.getInstance().getConfigDir().resolve("gadacz.json"));

		KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
		keyTalk = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.gadacz.talk", InputConstants.KEY_V, cat));
		keyShout = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.gadacz.shout", InputConstants.KEY_G, cat));
		keyMenu = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.gadacz.menu", InputConstants.KEY_B, cat));
		keyPlayers = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.gadacz.players", InputConstants.KEY_N, cat));
		keyMute = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.gadacz.mute", InputConstants.KEY_M, cat));

		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> startSession(mc, handler));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> stopSession());
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> stopSession());
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> registerCommands(dispatcher));
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "hud"), new Hud(this));
		// przycisk "Gadacz" w menu pauzy (Esc)
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (screen instanceof PauseScreen) {
				Screens.getWidgets(screen).add(Button.builder(Component.literal("Gadacz"), b -> mc.gui.setScreen(new GadaczScreen(screen)))
						.bounds(4, h - 24, 70, 20)
						.tooltip(Tooltip.create(Component.literal("Czat głosowy: ustawienia, grupa, gracze (klawisz B)")))
						.build());
			}
		});
	}

	public Config config() {
		return config;
	}

	public Voice voice() {
		return voice;
	}

	public KeyMapping keyMenu() {
		return keyMenu;
	}

	public KeyMapping keyPlayers() {
		return keyPlayers;
	}

	public boolean isTalkKeyDown() {
		return keyTalk.isDown() || keyShout.isDown();
	}

	// ------------------------------------------------------------------ sesja

	private void startSession(Minecraft mc, ClientPacketListener handler) {
		stopSession();
		// UUID nadany przez serwer (na serwerach offline różni się od UUID konta) – tak widzą nas inni w TAB
		selfId = handler.getLocalGameProfile().id();
		selfName = handler.getLocalGameProfile().name();
		updateSnapshot(mc);
		voice = new Voice(this, config);
		audio = new AudioEngine(voice, voice);
		net = new PeerManager(voice, new PeerManager.Options(config.parsedBrokers(), config.stunServers, true, config.udpPort));
		voice.attach(net, audio);
		applyAudioSettings();
		try {
			net.start();
			audio.start();
			LOG.info("Gadacz: start sesji głosowej");
		} catch (Exception e) {
			LOG.error("Gadacz: nie udało się uruchomić", e);
			message("Nie udało się uruchomić czatu głosowego: " + e.getMessage());
		}
	}

	private void stopSession() {
		if (net != null) net.close();
		if (audio != null) audio.close();
		net = null;
		audio = null;
		voice = null;
		positions.clear();
		online = Set.of();
	}

	public void applyAudioSettings() {
		AudioEngine a = audio;
		if (a == null) return;
		a.micGain = config.micGain;
		a.gateDb = config.noiseGateDb;
		a.master = config.masterVolume;
		a.deafened = config.deafened;
		boolean devChanged = !a.micDevice.equals(config.micDevice) || !a.speakerDevice.equals(config.speakerDevice);
		a.micDevice = config.micDevice;
		a.speakerDevice = config.speakerDevice;
		if (devChanged) a.reopenDevices();
	}

	// ------------------------------------------------------------------ tick

	private void tick(Minecraft mc) {
		while (keyMenu.consumeClick()) {
			if (mc.gui.screen() == null) mc.gui.setScreen(new GadaczScreen(null));
		}
		while (keyPlayers.consumeClick()) {
			if (mc.gui.screen() == null) mc.gui.setScreen(new GadaczScreen(null, GadaczScreen.Tab.PLAYERS));
		}
		while (keyMute.consumeClick()) {
			config.micMuted = !config.micMuted;
			config.save();
			mc.gui.hud.setOverlayMessage(Component.literal(config.micMuted ? "Mikrofon wyciszony" : "Mikrofon włączony")
					.withStyle(config.micMuted ? ChatFormatting.RED : ChatFormatting.GREEN), false);
		}
		if (voice == null || mc.player == null) return;
		updateSnapshot(mc);
		voice.tick();

		boolean shout = keyShout.isDown();
		boolean want = config.pushToTalk ? (keyTalk.isDown() || shout) : true;
		if (config.micMuted || config.deafened || mc.player.isDeadOrDying()) want = false;
		audio.transmitWanted = want;
		voice.micFlags = shout ? Voice.FLAG_SHOUT : (mc.player.isShiftKeyDown() ? Voice.FLAG_WHISPER : 0);
		if (audio.loopback && !(mc.gui.screen() instanceof GadaczScreen)) audio.loopback = false;
	}

	private void updateSnapshot(Minecraft mc) {
		ClientPacketListener conn = mc.getConnection();
		if (conn != null) {
			Set<UUID> ids = new HashSet<>();
			Map<UUID, String> nm = new HashMap<>();
			for (PlayerInfo info : conn.getOnlinePlayers()) {
				UUID id = info.getProfile().id();
				ids.add(id);
				nm.put(id, info.getProfile().name());
			}
			online = Set.copyOf(ids);
			names = Map.copyOf(nm);
		}
		if (mc.level != null) {
			Set<UUID> seen = new HashSet<>();
			for (AbstractClientPlayer p : mc.level.players()) {
				Vec3 e = p.getEyePosition();
				positions.put(p.getUUID(), new double[] {e.x, e.y, e.z});
				seen.add(p.getUUID());
			}
			positions.keySet().retainAll(seen);
			Camera cam = mc.gameRenderer.mainCamera();
			Vec3 c = cam.position();
			listener = new double[] {c.x, c.y, c.z, cam.yRot()};
		}
	}

	// ------------------------------------------------------------------ Voice.Game

	@Override
	public UUID selfId() {
		return selfId;
	}

	@Override
	public String selfName() {
		return selfName;
	}

	@Override
	public Set<UUID> onlinePlayers() {
		return online;
	}

	@Override
	public String nameOf(UUID id) {
		return names.get(id);
	}

	@Override
	public boolean proveIdentity(String serverId) {
		try {
			Minecraft mc = Minecraft.getInstance();
			mc.services().sessionService().joinServer(mc.getUser().getProfileId(), mc.getUser().getAccessToken(), serverId);
			return true;
		} catch (Exception e) {
			LOG.info("Gadacz: nie można potwierdzić tożsamości (konto offline?): {}", e.getMessage());
			return false;
		}
	}

	@Override
	public boolean verifyIdentity(String name, UUID id, String serverId) {
		try {
			var result = Minecraft.getInstance().services().sessionService().hasJoinedServer(name, serverId, null);
			return result != null && result.profile() != null && id.equals(result.profile().id());
		} catch (Exception e) {
			return false;
		}
	}

	@Override
	public double[] position(UUID id) {
		return positions.get(id);
	}

	@Override
	public double[] listener() {
		return listener;
	}

	@Override
	public void message(String text) {
		chat(Component.literal(text));
	}

	@Override
	public void inviteMessage(String fromName) {
		MutableComponent msg = Component.literal(fromName + " dzwoni do Ciebie! ").withStyle(ChatFormatting.YELLOW)
				.append(button("[Odbierz]", "/gadacz odbierz", ChatFormatting.GREEN))
				.append(Component.literal(" "))
				.append(button("[Odrzuć]", "/gadacz odrzuc", ChatFormatting.RED));
		chat(msg);
	}

	private static MutableComponent button(String label, String command, ChatFormatting color) {
		return Component.literal(label).withStyle(s -> s.withColor(color).withBold(true).withClickEvent(new ClickEvent.RunCommand(command)));
	}

	private void chat(Component c) {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> {
			if (mc.player != null) {
				mc.player.sendSystemMessage(Component.literal("[Gadacz] ").withStyle(ChatFormatting.AQUA).append(c.copy().withStyle(ChatFormatting.WHITE)));
			}
		});
	}

	@Override
	public void sound(Voice.Sound s) {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> {
			var instance = switch (s) {
				case JOIN -> SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.6f, 0.6f);
				case LEAVE -> SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 0.8f, 0.6f);
				case RING -> SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.2f, 0.8f);
				case CONNECT -> SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.4f, 0.6f);
				case HANGUP -> SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7f, 0.8f);
			};
			mc.getSoundManager().play(instance);
		});
	}

	// ------------------------------------------------------------------ komendy

	private void registerCommands(CommandDispatcher<FabricClientCommandSource> d) {
		d.register(ClientCommands.literal("gadacz")
				.executes(c -> status())
				.then(ClientCommands.literal("menu").executes(c -> {
					Minecraft mc = Minecraft.getInstance();
					mc.execute(() -> mc.gui.setScreen(new GadaczScreen(null)));
					return 1;
				}))
				.then(ClientCommands.literal("grupa")
						.then(ClientCommands.literal("stworz").then(groupArgs(true)))
						.then(ClientCommands.literal("dolacz").then(groupArgs(false)))
						.then(ClientCommands.literal("wyjdz").executes(c -> withVoice(Voice::leaveGroup))))
				.then(ClientCommands.literal("zadzwon")
						.then(ClientCommands.argument("gracz", StringArgumentType.word())
								.suggests((c, b) -> {
									Voice v = voice;
									if (v != null && v.net() != null) {
										for (Peer p : v.net().peers()) b.suggest(p.name);
									}
									return b.buildFuture();
								})
								.executes(c -> withVoice(v -> v.call(StringArgumentType.getString(c, "gracz"))))))
				.then(ClientCommands.literal("odbierz").executes(c -> withVoice(Voice::accept)))
				.then(ClientCommands.literal("odrzuc").executes(c -> withVoice(Voice::decline)))
				.then(ClientCommands.literal("rozlacz").executes(c -> withVoice(Voice::hangup)))
				.then(ClientCommands.literal("nieprzeszkadzac").executes(c -> withVoice(v -> v.setDoNotDisturb(!config.doNotDisturb)))));
	}

	private com.mojang.brigadier.builder.RequiredArgumentBuilder<FabricClientCommandSource, String> groupArgs(boolean create) {
		return ClientCommands.argument("nazwa", StringArgumentType.word())
				.executes(c -> joinGroup(c, null, create))
				.then(ClientCommands.argument("haslo", StringArgumentType.word())
						.executes(c -> joinGroup(c, StringArgumentType.getString(c, "haslo"), create)));
	}

	private int joinGroup(CommandContext<FabricClientCommandSource> c, String password, boolean create) {
		String name = StringArgumentType.getString(c, "nazwa");
		return withVoice(v -> v.joinGroup(name, password, create));
	}

	private int withVoice(java.util.function.Consumer<Voice> action) {
		Voice v = voice;
		if (v == null) {
			message("Czat głosowy działa po wejściu na serwer lub do świata.");
			return 0;
		}
		action.accept(v);
		return 1;
	}

	private int status() {
		Voice v = voice;
		if (v == null || net == null) {
			message("Czat głosowy nie jest uruchomiony (wejdź do świata).");
			return 1;
		}
		int direct = 0;
		int relay = 0;
		for (Peer p : net.peers()) {
			if (p.link() == Peer.Link.DIRECT) direct++;
			else relay++;
		}
		message("Przekaźniki: " + net.connectedBrokers() + "/" + net.totalBrokers()
				+ " | gracze z modem: " + net.peers().size() + " (bezpośrednio " + direct + ", przez przekaźnik " + relay + ")"
				+ (v.groupName() != null ? " | grupa: " + v.groupName() : "")
				+ (v.callPartner() != null ? " | rozmowa: " + nameOf(v.callPartner()) : ""));
		message("Komendy: /gadacz grupa stworz|dolacz <nazwa> [hasło], /gadacz grupa wyjdz, /gadacz zadzwon <gracz>, "
				+ "/gadacz odbierz|odrzuc|rozlacz, /gadacz nieprzeszkadzac, /gadacz menu");
		return 1;
	}
}
