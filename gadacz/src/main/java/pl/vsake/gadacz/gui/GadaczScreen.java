package pl.vsake.gadacz.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import pl.vsake.gadacz.Config;
import pl.vsake.gadacz.GadaczClient;
import pl.vsake.gadacz.Voice;
import pl.vsake.gadacz.audio.AudioEngine;
import pl.vsake.gadacz.net.Peer;
import pl.vsake.gadacz.net.PeerManager;

/** Menu Gadacza z zakładkami. Otwierane klawiszem B (gracze: N) albo przyciskiem w menu pauzy. */
public final class GadaczScreen extends Screen {
	public enum Tab {
		TALK("Mówienie"), VOLUME("Głośność"), GROUP("Grupa"), PLAYERS("Gracze"), DEVICES("Urządzenia");

		final String label;

		Tab(String label) {
			this.label = label;
		}
	}

	private static final String[] CORNERS = {"lewy górny", "prawy górny", "lewy dolny", "prawy dolny"};
	private static final int ROW = 22;
	private static Tab lastTab = Tab.TALK;
	private static String groupNameText = "";
	private static String groupPassText = "";

	private final Screen parent;
	private Tab tab;
	private int page;
	private int x0, y0, x1, y1;
	private int cx, cy, cw, ch;
	private int mouseX, mouseY;
	private String stateSig = "";
	private final List<Peer> shownPeers = new ArrayList<>();
	private int pages = 1;

	public GadaczScreen(Screen parent) {
		this(parent, lastTab);
	}

	public GadaczScreen(Screen parent, Tab tab) {
		super(Component.literal("Gadacz"));
		this.parent = parent;
		this.tab = tab;
	}

	public Tab tab() {
		return tab;
	}

	private static GadaczClient mod() {
		return GadaczClient.get();
	}

	private static Config cfg() {
		return mod().config();
	}

	private static Voice voice() {
		return mod().voice();
	}

	private static AudioEngine audio() {
		Voice v = voice();
		return v == null ? null : v.audio();
	}

	private static PeerManager net() {
		Voice v = voice();
		return v == null ? null : v.net();
	}

	// ------------------------------------------------------------------ układ

	@Override
	protected void init() {
		int pw = Math.min(380, width - 12);
		int ph = Math.min(236, height - 8);
		x0 = (width - pw) / 2;
		y0 = (height - ph) / 2;
		x1 = x0 + pw;
		y1 = y0 + ph;

		Tab[] tabs = Tab.values();
		int gap = 2;
		int tabW = (pw - 12 - gap * (tabs.length - 1)) / tabs.length;
		for (int i = 0; i < tabs.length; i++) {
			Tab t = tabs[i];
			Component label = t == tab ? Component.literal(t.label).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD) : Component.literal(t.label);
			addRenderableWidget(Button.builder(label, b -> switchTab(t)).bounds(x0 + 6 + i * (tabW + gap), y0 + 21, tabW, 18).build());
		}

		cx = x0 + 10;
		cw = pw - 20;
		cy = y0 + 46;
		ch = (y1 - 28) - cy;

		addRenderableWidget(Button.builder(Component.literal("Gotowe"), b -> onClose()).bounds(x1 - 96, y1 - 24, 88, 20).build());

		switch (tab) {
			case TALK -> initTalk();
			case VOLUME -> initVolume();
			case GROUP -> initGroup();
			case PLAYERS -> initPlayers();
			case DEVICES -> initDevices();
		}
		stateSig = signature();
	}

	private int col(int c) {
		return c == 0 ? cx : cx + (cw + 8) / 2;
	}

	private int colW() {
		return (cw - 8) / 2;
	}

	private int row(int r) {
		return cy + r * ROW;
	}

	private void switchTab(Tab t) {
		tab = t;
		lastTab = t;
		page = 0;
		rebuildWidgets();
	}

	private Button toggle(int c, int r, String name, boolean value, String tip, Consumer<Button> action) {
		Button b = Button.builder(Theme.toggle(name, value), action::accept).bounds(col(c), row(r), colW(), 20)
				.tooltip(Tooltip.create(Component.literal(tip))).build();
		return addRenderableWidget(b);
	}

	private Slider slider(int c, int r, double min, double max, double value, java.util.function.DoubleFunction<String> label, String tip,
			java.util.function.DoubleConsumer onChange) {
		Slider s = new Slider(col(c), row(r), colW(), min, max, value, label, onChange);
		s.setTooltip(Tooltip.create(Component.literal(tip)));
		return addRenderableWidget(s);
	}

	private static void apply() {
		cfg().save();
		mod().applyAudioSettings();
	}

	// ------------------------------------------------------------------ zakładka: Mówienie

	private void initTalk() {
		Config c = cfg();
		addRenderableWidget(Button.builder(Component.literal(c.pushToTalk ? "Tryb: przytrzymaj klawisz" : "Tryb: aktywacja głosem"), b -> {
			c.pushToTalk = !c.pushToTalk;
			apply();
			rebuildWidgets();
		}).bounds(col(0), row(0), colW(), 20).tooltip(Tooltip.create(Component.literal(
				"Przytrzymaj klawisz (domyślnie V), żeby mówić,\nalbo mów, a mod sam wykryje głos (bramka szumów)."))).build());
		toggle(1, 0, "Mikrofon", !c.micMuted, "Wyciszenie mikrofonu (klawisz M).", b -> {
			c.micMuted = !c.micMuted;
			apply();
			b.setMessage(Theme.toggle("Mikrofon", !c.micMuted));
		});
		toggle(0, 1, "Wycisz wszystko", c.deafened, "Nie słyszysz nikogo i nikt nie słyszy Ciebie.", b -> {
			c.deafened = !c.deafened;
			apply();
			b.setMessage(Theme.toggle("Wycisz wszystko", c.deafened));
		});
		toggle(1, 1, "Nie przeszkadzać", c.doNotDisturb, "Nikt nie może do Ciebie zadzwonić.", b -> {
			Voice v = voice();
			if (v != null) v.setDoNotDisturb(!c.doNotDisturb);
			else {
				c.doNotDisturb = !c.doNotDisturb;
				c.save();
			}
			b.setMessage(Theme.toggle("Nie przeszkadzać", c.doNotDisturb));
		});
		slider(0, 2, -100, 0, c.noiseGateDb, v -> v <= -99 ? "Bramka szumów: WYŁ" : "Bramka szumów: " + Math.round(v) + " dB",
				"Dźwięki cichsze niż próg nie są wysyłane (szum, klawiatura).\nBiała kreska na wskaźniku poniżej to próg.", v -> {
					c.noiseGateDb = (float) v;
					apply();
				});
		slider(1, 2, 0, 4, c.micGain, v -> Slider.percent("Wzmocnienie mikr.", v), "Podgłośnij za cichy mikrofon.", v -> {
			c.micGain = (float) v;
			apply();
		});
		addRenderableWidget(Button.builder(Theme.toggle("Test mikrofonu", isLoopback()), b -> {
			AudioEngine a = audio();
			if (a != null) a.loopback = !a.loopback;
			b.setMessage(Theme.toggle("Test mikrofonu", isLoopback()));
		}).bounds(col(0), row(4), colW(), 20).tooltip(Tooltip.create(Component.literal(
				"Słyszysz siebie tak, jak słyszą Cię inni.\nNajlepiej w słuchawkach, inaczej będzie piszczeć."))).build());
	}

	private static boolean isLoopback() {
		AudioEngine a = audio();
		return a != null && a.loopback;
	}

	private void paintTalk(GuiGraphicsExtractor g) {
		AudioEngine a = audio();
		int y = row(3) + 2;
		g.text(font, "Poziom mikrofonu", cx, y, Theme.TEXT_DIM, false);
		int mx = cx + font.width("Poziom mikrofonu") + 8;
		float lvl = a == null ? 0 : Math.max(0, Math.min(1, (a.levelDb + 100) / 100f));
		float th = (cfg().noiseGateDb + 100) / 100f;
		Theme.meter(g, mx, y, cx + cw - mx, 8, lvl, th, a != null && a.gateOpen);
		String status;
		int color;
		if (a == null) {
			status = "Wejdź do świata, aby używać mikrofonu";
			color = Theme.TEXT_DIM;
		} else if (a.micError != null) {
			status = "Brak mikrofonu – sprawdź zakładkę Urządzenia";
			color = Theme.BAD;
		} else if (a.transmitting) {
			status = "● Nadajesz";
			color = Theme.GOOD;
		} else if (cfg().pushToTalk) {
			status = "Przytrzymaj V, żeby mówić";
			color = Theme.TEXT_DIM;
		} else {
			status = "Czekam na głos…";
			color = Theme.TEXT_DIM;
		}
		List<String> lines = Theme.wrap(font, status, colW());
		if (lines.size() == 1) {
			g.text(font, lines.get(0), col(1), row(4) + 6, color, false);
		} else {
			g.text(font, Theme.fit(font, lines.get(0), colW()), col(1), row(4) + 1, color, false);
			g.text(font, Theme.fit(font, String.join(" ", lines.subList(1, lines.size())), colW()), col(1), row(4) + 11, color, false);
		}
		int hy = row(5) + 8;
		if (hy + 9 <= y1 - 32) {
			Config c = cfg();
			String hint = "Zasięg: szept " + Math.round(c.whisperRange) + " · zwykły " + Math.round(c.normalRange) + " · krzyk "
					+ Math.round(c.shoutRange) + " bloków";
			g.text(font, Theme.fit(font, hint, cw), cx, hy, 0xFF707880, false);
		}
	}

	// ------------------------------------------------------------------ zakładka: Głośność

	private void initVolume() {
		Config c = cfg();
		slider(0, 0, 0, 2, c.masterVolume, v -> Slider.percent("Ogólna", v), "Głośność wszystkich głosów.", v -> {
			c.masterVolume = (float) v;
			apply();
		});
		slider(1, 0, 0, 2, c.proximityVolume, v -> Slider.percent("Zbliżeniowe", v), "Gracze obok Ciebie (głos przestrzenny).", v -> {
			c.proximityVolume = (float) v;
			apply();
		});
		slider(0, 1, 0, 2, c.groupVolume, v -> Slider.percent("Grupa", v), "Członkowie Twojej grupy.", v -> {
			c.groupVolume = (float) v;
			apply();
		});
		slider(1, 1, 0, 2, c.privateVolume, v -> Slider.percent("Rozmowa prywatna", v), "Rozmowa 1 na 1.", v -> {
			c.privateVolume = (float) v;
			apply();
		});
		toggle(0, 3, "Wskaźnik na ekranie", c.hudEnabled, "Mały wskaźnik: czy mówisz, grupa, rozmowa.", b -> {
			c.hudEnabled = !c.hudEnabled;
			c.save();
			b.setMessage(Theme.toggle("Wskaźnik na ekranie", c.hudEnabled));
		});
		addRenderableWidget(Button.builder(Component.literal("Róg: " + CORNERS[c.hudCorner]), b -> {
			c.hudCorner = (c.hudCorner + 1) % 4;
			c.save();
			b.setMessage(Component.literal("Róg: " + CORNERS[c.hudCorner]));
		}).bounds(col(1), row(3), colW(), 20).tooltip(Tooltip.create(Component.literal("W którym rogu ekranu jest wskaźnik."))).build());
		toggle(0, 4, "Pokazuj, kto mówi", c.hudShowSpeakers, "Lista mówiących graczy pod wskaźnikiem.", b -> {
			c.hudShowSpeakers = !c.hudShowSpeakers;
			c.save();
			b.setMessage(Theme.toggle("Pokazuj, kto mówi", c.hudShowSpeakers));
		});
	}

	private void paintVolume(GuiGraphicsExtractor g) {
		int y = row(2) + 8;
		g.text(font, "Wskaźnik na ekranie", cx, y, Theme.ACCENT, false);
		g.fill(cx + font.width("Wskaźnik na ekranie") + 6, y + 4, cx + cw, y + 5, 0x40FFFFFF);
	}

	// ------------------------------------------------------------------ zakładka: Grupa i rozmowy

	private void initGroup() {
		Voice v = voice();
		int w = colW();
		if (v == null || v.groupName() == null) {
			EditBox name = new EditBox(font, col(0), row(1), w, 18, Component.literal("Nazwa grupy"));
			name.setMaxLength(32);
			name.setValue(groupNameText);
			name.setHint(Component.literal("nazwa grupy").withStyle(ChatFormatting.DARK_GRAY));
			name.setResponder(s -> groupNameText = s);
			addRenderableWidget(name);
			EditBox pass = new EditBox(font, col(0), row(2), w, 18, Component.literal("Hasło"));
			pass.setMaxLength(32);
			pass.setValue(groupPassText);
			pass.setHint(Component.literal("hasło (opcjonalnie)").withStyle(ChatFormatting.DARK_GRAY));
			pass.setResponder(s -> groupPassText = s);
			addRenderableWidget(pass);
			Button join = addRenderableWidget(Button.builder(Component.literal("Stwórz / dołącz"), b -> {
				Voice vv = voice();
				String n = groupNameText.trim().replace(' ', '_');
				if (vv == null || n.isEmpty()) return;
				vv.joinGroup(n, groupPassText.trim(), false);
				rebuildWidgets();
			}).bounds(col(0), row(3), w, 20).tooltip(Tooltip.create(Component.literal(
					"Kto wpisze tę samą nazwę i hasło, jest w tej samej grupie.\nGrupa słyszy się z każdej odległości."))).build());
			join.active = v != null;
		} else {
			addRenderableWidget(Button.builder(Component.literal("Opuść grupę"), b -> {
				Voice vv = voice();
				if (vv != null) vv.leaveGroup();
				rebuildWidgets();
			}).bounds(col(0), row(4), w, 20).build());
		}

		if (v != null && v.callPartner() != null) {
			addRenderableWidget(Button.builder(Component.literal("Rozłącz").withStyle(ChatFormatting.RED), b -> {
				voice().hangup();
				rebuildWidgets();
			}).bounds(col(1), row(2), w, 20).build());
		} else if (v != null && v.incomingInvite() != null) {
			int hw = (w - 4) / 2;
			addRenderableWidget(Button.builder(Component.literal("Odbierz").withStyle(ChatFormatting.GREEN), b -> {
				voice().accept();
				rebuildWidgets();
			}).bounds(col(1), row(2), hw, 20).build());
			addRenderableWidget(Button.builder(Component.literal("Odrzuć").withStyle(ChatFormatting.RED), b -> {
				voice().decline();
				rebuildWidgets();
			}).bounds(col(1) + hw + 4, row(2), hw, 20).build());
		} else if (v != null && v.outgoingInvite() != null) {
			addRenderableWidget(Button.builder(Component.literal("Anuluj"), b -> {
				voice().hangup();
				rebuildWidgets();
			}).bounds(col(1), row(2), w, 20).build());
		} else {
			addRenderableWidget(Button.builder(Component.literal("Wybierz gracza…"), b -> switchTab(Tab.PLAYERS))
					.bounds(col(1), row(2), w, 20).build());
		}
		Config c = cfg();
		toggle(1, 4, "Nie przeszkadzać", c.doNotDisturb, "Nikt nie może do Ciebie zadzwonić.", b -> {
			Voice vv = voice();
			if (vv != null) vv.setDoNotDisturb(!c.doNotDisturb);
			else c.doNotDisturb = !c.doNotDisturb;
			b.setMessage(Theme.toggle("Nie przeszkadzać", c.doNotDisturb));
		});
	}

	private void paintGroup(GuiGraphicsExtractor g) {
		Voice v = voice();
		int w = colW();
		Theme.icon(g, Theme.ICON_GROUP, col(0), row(0) + 3, 10);
		Theme.icon(g, Theme.ICON_CALL, col(1), row(0) + 3, 10);
		if (v == null || v.groupName() == null) {
			g.text(font, "Grupa", col(0) + 14, row(0) + 4, Theme.ACCENT, false);
		} else {
			g.text(font, Theme.fit(font, "Grupa: " + v.groupName(), w - 14), col(0) + 14, row(0) + 4, Theme.ACCENT, false);
			List<Peer> members = v.groupMembers();
			int y = row(1);
			if (members.isEmpty()) {
				g.text(font, "Na razie jesteś sam.", col(0), y + 4, Theme.TEXT_DIM, false);
				g.text(font, "Inni wpisują tę samą nazwę", col(0), y + 16, Theme.TEXT_DIM, false);
				g.text(font, "i hasło.", col(0), y + 28, Theme.TEXT_DIM, false);
			}
			for (int i = 0; i < Math.min(members.size(), 5); i++) {
				Peer p = members.get(i);
				boolean speaking = v.audio() != null && v.audio().isSpeaking(p.uuid);
				Theme.dot(g, col(0), y + 2 + i * 11, speaking ? Theme.GOOD : 0xFF606870);
				g.text(font, Theme.fit(font, p.name, w - 10), col(0) + 9, y + 1 + i * 11, speaking ? Theme.GOOD : Theme.TEXT, false);
			}
			if (members.size() > 5) g.text(font, "+" + (members.size() - 5) + " więcej", col(0) + 9, y + 56, Theme.TEXT_DIM, false);
		}

		g.text(font, "Rozmowa prywatna", col(1) + 14, row(0) + 4, Theme.WARN, false);
		String line;
		int color = Theme.TEXT;
		if (v == null) {
			line = "Wejdź do świata.";
			color = Theme.TEXT_DIM;
		} else if (v.callPartner() != null) {
			line = "Rozmawiasz z " + nameOf(v.callPartner());
			color = Theme.GOOD;
		} else if (v.incomingInvite() != null) {
			line = nameOf(v.incomingInvite()) + " dzwoni!";
			color = Theme.WARN;
		} else if (v.outgoingInvite() != null) {
			line = "Dzwonię do " + nameOf(v.outgoingInvite()) + "…";
		} else {
			line = "Zadzwoń do gracza z modem.";
			color = Theme.TEXT_DIM;
		}
		g.text(font, Theme.fit(font, line, w), col(1), row(1) + 6, color, false);
	}

	private static String nameOf(UUID id) {
		PeerManager n = net();
		Peer p = n == null ? null : n.peer(id);
		return p != null ? p.name : "?";
	}

	// ------------------------------------------------------------------ zakładka: Gracze

	private int rowsPerPage() {
		return Math.max(1, ch / 24);
	}

	private void initPlayers() {
		shownPeers.clear();
		List<Peer> all = new ArrayList<>();
		PeerManager n = net();
		if (n != null) all.addAll(n.peers());
		all.sort(Comparator.comparing(p -> p.name.toLowerCase()));
		int per = rowsPerPage();
		pages = Math.max(1, (all.size() + per - 1) / per);
		page = Math.max(0, Math.min(page, pages - 1));
		for (int i = page * per; i < Math.min(all.size(), (page + 1) * per); i++) shownPeers.add(all.get(i));

		Config c = cfg();
		Voice v = voice();
		int callW = 56;
		int sliderW = Math.min(100, cw - 200);
		int muteW = 50;
		for (int i = 0; i < shownPeers.size(); i++) {
			Peer p = shownPeers.get(i);
			int y = cy + i * 24 + 2;
			int xr = cx + cw - 2;
			boolean inCall = v != null && p.uuid.equals(v.callPartner());
			addRenderableWidget(Button.builder(Component.literal(inCall ? "Rozłącz" : "Zadzwoń").withStyle(inCall ? ChatFormatting.RED : ChatFormatting.RESET), b -> {
				Voice vv = voice();
				if (vv == null) return;
				if (p.uuid.equals(vv.callPartner())) vv.hangup();
				else vv.call(p.name);
				rebuildWidgets();
			}).bounds(xr - callW, y, callW, 20).tooltip(Tooltip.create(Component.literal(p.dnd ? p.name + " ma włączone „nie przeszkadzać”." : "Rozmowa 1 na 1 – słyszycie tylko siebie."))).build())
					.active = inCall || !p.dnd;
			Slider s = new Slider(xr - callW - 4 - sliderW, y, sliderW, 0, 2, c.volumeOf(p.uuid), val -> Slider.percent("Głośność", val), val -> {
				if (Math.abs(val - 1) < 0.02) c.playerVolume.remove(p.uuid.toString());
				else c.playerVolume.put(p.uuid.toString(), (float) val);
				c.save();
			});
			addRenderableWidget(s);
			boolean muted = c.isMuted(p.uuid);
			addRenderableWidget(Button.builder(muteLabel(muted), b -> {
				boolean m = !c.isMuted(p.uuid);
				if (m) c.mutedPlayers.put(p.uuid.toString(), true);
				else c.mutedPlayers.remove(p.uuid.toString());
				c.save();
				b.setMessage(muteLabel(m));
			}).bounds(xr - callW - 8 - sliderW - muteW, y, muteW, 20).tooltip(Tooltip.create(Component.literal("Nie słyszysz tego gracza (tylko u Ciebie)."))).build());
		}

		Button prev = addRenderableWidget(Button.builder(Component.literal("<"), b -> {
			page--;
			rebuildWidgets();
		}).bounds(x0 + 8, y1 - 24, 20, 20).build());
		prev.active = page > 0;
		Button next = addRenderableWidget(Button.builder(Component.literal(">"), b -> {
			page++;
			rebuildWidgets();
		}).bounds(x0 + 64, y1 - 24, 20, 20).build());
		next.active = page < pages - 1;
	}

	private static Component muteLabel(boolean muted) {
		return muted ? Component.literal("Odcisz").withStyle(ChatFormatting.RED) : Component.literal("Wycisz");
	}

	private void paintPlayers(GuiGraphicsExtractor g) {
		g.centeredText(font, (page + 1) + "/" + pages, x0 + 46, y1 - 18, Theme.TEXT_DIM);
		if (shownPeers.isEmpty()) {
			int y = cy + ch / 2 - 16;
			g.centeredText(font, "Nikt tu jeszcze nie ma Gadacza.", (x0 + x1) / 2, y, Theme.TEXT);
			g.centeredText(font, "Gracze z modem pojawią się tu sami po kilku sekundach.", (x0 + x1) / 2, y + 12, Theme.TEXT_DIM);
			return;
		}
		Voice v = voice();
		var conn = minecraft.getConnection();
		int nameW = cw - 2 - 56 - 4 - Math.min(100, cw - 200) - 4 - 50 - 4 - 24;
		for (int i = 0; i < shownPeers.size(); i++) {
			Peer p = shownPeers.get(i);
			int y = cy + i * 24;
			boolean speaking = v != null && v.audio() != null && v.audio().isSpeaking(p.uuid);
			Theme.rounded(g, cx - 2, y, cx + cw, y + 24 - 1, i % 2 == 0 ? Theme.ROW_ALT : 0x10FFFFFF);
			if (speaking) g.fill(cx - 2, y + 1, cx, y + 22, Theme.GOOD);
			PlayerInfo info = conn == null ? null : conn.getPlayerInfo(p.uuid);
			Theme.face(g, font, info, p.name, cx + 2, y + 4, 16);
			if (speaking) g.outline(cx + 1, y + 3, 18, 18, Theme.GOOD);
			int tx = cx + 22;
			var nameC = Theme.colored(Theme.fit(font, p.name, nameW - 12), speaking ? Theme.GOOD : Theme.TEXT);
			if (Boolean.TRUE.equals(p.verified)) nameC.append(Theme.colored(" ✔", Theme.GOOD));
			else if (Boolean.FALSE.equals(p.verified)) nameC.append(Theme.colored(" ✖", Theme.BAD));
			g.text(font, nameC, tx, y + 3, Theme.TEXT, false);
			String link;
			int lc;
			switch (p.link()) {
				case DIRECT -> {
					link = "bezpośrednio";
					lc = Theme.GOOD;
				}
				case RELAY -> {
					link = "przez przekaźnik";
					lc = Theme.WARN;
				}
				default -> {
					link = "łączenie…";
					lc = Theme.TEXT_DIM;
				}
			}
			String extra = "";
			if (v != null && v.inMyGroup(p)) extra += " · grupa";
			if (p.dnd) extra += " · DND";
			Theme.dot(g, tx, y + 14, lc);
			g.text(font, Theme.fit(font, link + extra, nameW - 8), tx + 8, y + 13, Theme.TEXT_DIM, false);
			if (mouseX >= cx && mouseX < tx + nameW && mouseY >= y && mouseY < y + 23) {
				g.setComponentTooltipForNextFrame(font, playerTooltip(p, v), mouseX, mouseY);
			}
		}
	}

	private static List<Component> playerTooltip(Peer p, Voice v) {
		List<Component> t = new ArrayList<>();
		t.add(Component.literal(p.name).withStyle(ChatFormatting.BOLD));
		if (Boolean.TRUE.equals(p.verified)) t.add(Theme.colored("✔ Konto potwierdzone przez Mojang", Theme.GOOD));
		else if (Boolean.FALSE.equals(p.verified)) t.add(Theme.colored("✖ Konto niepotwierdzone – ktoś może się podszywać", Theme.BAD));
		else t.add(Theme.colored("Sprawdzam konto…", Theme.TEXT_DIM));
		t.add(Theme.colored(switch (p.link()) {
			case DIRECT -> "Połączenie bezpośrednie – najlepsza jakość";
			case RELAY -> "Przez przekaźnik – sieć nie pozwala na bezpośrednie";
			default -> "Łączenie…";
		}, Theme.TEXT_DIM));
		if (v != null && v.inMyGroup(p)) t.add(Theme.colored("W Twojej grupie", Theme.INFO));
		if (v != null && p.uuid.equals(v.callPartner())) t.add(Theme.colored("Rozmawiacie prywatnie", Theme.WARN));
		if (p.dnd) t.add(Theme.colored("Nie przeszkadzać – nie można dzwonić", Theme.TEXT_DIM));
		return t;
	}

	// ------------------------------------------------------------------ zakładka: Urządzenia

	private void initDevices() {
		Config c = cfg();
		addRenderableWidget(deviceButton(row(1), true, c));
		addRenderableWidget(deviceButton(row(3), false, c));
		addRenderableWidget(Button.builder(Component.literal("Odśwież urządzenia"), b -> {
			AudioEngine a = audio();
			if (a != null) a.reopenDevices();
		}).bounds(cx, row(4) + 6, colW(), 20).tooltip(Tooltip.create(Component.literal("Ponownie otwiera mikrofon i głośniki (np. po podłączeniu słuchawek)."))).build());
	}

	private Button deviceButton(int y, boolean mic, Config c) {
		return Button.builder(Component.literal(deviceLabel(mic ? c.micDevice : c.speakerDevice)), b -> {
			List<String> list = new ArrayList<>();
			list.add("");
			list.addAll(mic ? AudioEngine.microphones() : AudioEngine.speakers());
			String cur = mic ? c.micDevice : c.speakerDevice;
			String next = list.get((list.indexOf(cur) + 1) % list.size());
			if (mic) c.micDevice = next;
			else c.speakerDevice = next;
			apply();
			b.setMessage(Component.literal(deviceLabel(next)));
		}).bounds(cx, y, cw, 20).tooltip(Tooltip.create(Component.literal("Kliknij, żeby przełączyć na następne urządzenie."))).build();
	}

	private String deviceLabel(String dev) {
		return Theme.fit(font, dev.isEmpty() ? "Domyślne urządzenie systemu" : dev, cw - 16);
	}

	private void paintDevices(GuiGraphicsExtractor g) {
		AudioEngine a = audio();
		Theme.icon(g, Theme.ICON_MIC, cx, row(0) + 6, 10);
		g.text(font, "Mikrofon", cx + 14, row(0) + 7, Theme.ACCENT, false);
		g.text(font, "Głośniki / słuchawki", cx + 14, row(2) + 7, Theme.ACCENT, false);
		int sx = col(1);
		int y = row(4) + 8;
		if (a == null) {
			g.text(font, "Wejdź do świata.", sx, y + 4, Theme.TEXT_DIM, false);
		} else {
			g.text(font, Theme.fit(font, a.micError == null ? "✔ mikrofon działa" : "✖ mikrofon: " + a.micError, colW()), sx, y, a.micError == null ? Theme.GOOD : Theme.BAD, false);
			g.text(font, Theme.fit(font, a.speakerError == null ? "✔ głośniki działają" : "✖ głośniki: " + a.speakerError, colW()), sx, y + 11, a.speakerError == null ? Theme.GOOD : Theme.BAD, false);
		}
	}

	// ------------------------------------------------------------------ rysowanie

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		this.mouseX = mouseX;
		this.mouseY = mouseY;
		Theme.panel(g, x0, y0, x1, y1, 17);
		Theme.icon(g, Theme.ICON_MIC, x0 + 6, y0 + 4, 10);
		g.text(font, "Gadacz", x0 + 19, y0 + 5, Theme.TEXT, true);
		g.text(font, "czat głosowy", x0 + 23 + font.width("Gadacz"), y0 + 5, Theme.TEXT_DIM, false);
		paintStatus(g);
		// podkreślenie wybranej zakładki
		Tab[] tabs = Tab.values();
		int tabW = (x1 - x0 - 12 - 2 * (tabs.length - 1)) / tabs.length;
		int tx = x0 + 6 + tab.ordinal() * (tabW + 2);
		g.fill(tx + 2, y0 + 40, tx + tabW - 2, y0 + 42, Theme.ACCENT);
		g.fill(x0 + 6, y1 - 29, x1 - 6, y1 - 28, 0x30FFFFFF);

		super.extractRenderState(g, mouseX, mouseY, a);

		switch (tab) {
			case TALK -> paintTalk(g);
			case VOLUME -> paintVolume(g);
			case GROUP -> paintGroup(g);
			case PLAYERS -> paintPlayers(g);
			case DEVICES -> paintDevices(g);
		}
		if (tab != Tab.PLAYERS) {
			g.text(font, Theme.fit(font, "V – mów · G – krzycz · kucanie – szept · M – wycisz", x1 - x0 - 120), x0 + 10, y1 - 18, 0xFF707880, false);
		}
	}

	private void paintStatus(GuiGraphicsExtractor g) {
		PeerManager n = net();
		String text;
		int color;
		if (n == null) {
			text = "offline";
			color = 0xFF808890;
		} else {
			int ok = n.connectedBrokers();
			int peers = n.peers().size();
			text = (ok == 0 ? "brak połączenia" : "połączono " + ok + "/" + n.totalBrokers()) + " · " + peers + (peers == 1 ? " gracz" : " graczy");
			color = ok == 0 ? Theme.BAD : ok < n.totalBrokers() ? Theme.WARN : Theme.GOOD;
		}
		int w = font.width(text);
		g.text(font, text, x1 - 8 - w, y0 + 5, Theme.TEXT_DIM, false);
		Theme.dot(g, x1 - 16 - w, y0 + 6, color);
	}

	// ------------------------------------------------------------------ zachowanie

	private String signature() {
		Voice v = voice();
		PeerManager n = net();
		StringBuilder sb = new StringBuilder();
		if (v != null) sb.append(v.groupName()).append('|').append(v.callPartner()).append('|').append(v.incomingInvite()).append('|').append(v.outgoingInvite());
		if (n != null && tab == Tab.PLAYERS) {
			n.peers().stream().map(p -> p.uuid + ":" + p.dnd).sorted().forEach(sb::append);
		}
		return sb.toString();
	}

	@Override
	public void tick() {
		if (!signature().equals(stateSig)) rebuildWidgets();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		boolean typing = getFocused() instanceof EditBox;
		if (!typing && KeyMappingHelper.isActiveAndMatches(mod().keyMenu(), event)) {
			onClose();
			return true;
		}
		if (!typing && KeyMappingHelper.isActiveAndMatches(mod().keyPlayers(), event)) {
			if (tab == Tab.PLAYERS) onClose();
			else switchTab(Tab.PLAYERS);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		AudioEngine a = audio();
		if (a != null) a.loopback = false;
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Do testów: punkt (w jednostkach GUI) nad nickiem pierwszego gracza na liście. */
	public int[] firstPlayerNameForTest() {
		return new int[] {cx + 30, cy + 7};
	}

	/** Do testów: wszystkie przyciski i suwaki. */
	public List<AbstractWidget> widgetsForTest() {
		List<AbstractWidget> out = new ArrayList<>();
		for (var c : children()) if (c instanceof AbstractWidget w) out.add(w);
		return out;
	}
}
