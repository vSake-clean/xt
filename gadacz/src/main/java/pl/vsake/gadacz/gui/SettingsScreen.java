package pl.vsake.gadacz.gui;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import pl.vsake.gadacz.Config;
import pl.vsake.gadacz.GadaczClient;
import pl.vsake.gadacz.Voice;
import pl.vsake.gadacz.audio.AudioEngine;

/** Menu Gadacza (klawisz B): tryb mówienia, wyciszenia, głośności, bramka szumów, test mikrofonu, urządzenia. */
public final class SettingsScreen extends Screen {
	private final Screen parent;
	private int meterX;
	private int meterY;
	private int meterW;
	private int hintY;

	public SettingsScreen(Screen parent) {
		super(Component.literal("Gadacz – czat głosowy"));
		this.parent = parent;
	}

	private static String onOff(boolean b) {
		return b ? "WŁ" : "WYŁ";
	}

	@Override
	protected void init() {
		GadaczClient mod = GadaczClient.get();
		Config c = mod.config();
		int colW = 150;
		int gap = 10;
		int left = width / 2 - colW - gap / 2;
		int right = width / 2 + gap / 2;
		int dy = 22;
		int y0 = Math.max(34, (height - (dy * 7 + 24)) / 2 + 10);

		// lewa kolumna: przełączniki
		addRenderableWidget(Button.builder(Component.literal(modeLabel(c)), b -> {
			c.pushToTalk = !c.pushToTalk;
			save(b, modeLabel(c));
		}).bounds(left, y0, colW, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Mikrofon: " + onOff(!c.micMuted)), b -> {
			c.micMuted = !c.micMuted;
			save(b, "Mikrofon: " + onOff(!c.micMuted));
		}).bounds(left, y0 + dy, colW, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Wycisz wszystko: " + onOff(c.deafened)), b -> {
			c.deafened = !c.deafened;
			save(b, "Wycisz wszystko: " + onOff(c.deafened));
		}).bounds(left, y0 + dy * 2, colW, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Nie przeszkadzać: " + onOff(c.doNotDisturb)), b -> {
			Voice v = mod.voice();
			if (v != null) v.setDoNotDisturb(!c.doNotDisturb);
			else c.doNotDisturb = !c.doNotDisturb;
			save(b, "Nie przeszkadzać: " + onOff(c.doNotDisturb));
		}).bounds(left, y0 + dy * 3, colW, 20).build());
		addRenderableWidget(Button.builder(Component.literal(testLabel()), b -> {
			AudioEngine a = audio();
			if (a != null) a.loopback = !a.loopback;
			b.setMessage(Component.literal(testLabel()));
		}).bounds(left, y0 + dy * 4, colW, 20).build());
		addRenderableWidget(deviceButton(left, y0 + dy * 5, colW, "Mikrofon", true));
		addRenderableWidget(deviceButton(left, y0 + dy * 6, colW, "Głośnik", false));

		// prawa kolumna: suwaki
		addRenderableWidget(new Slider(right, y0, colW, 0, 2, c.masterVolume, v -> Slider.percent("Głośność ogólna", v), v -> {
			c.masterVolume = (float) v;
			apply();
		}));
		addRenderableWidget(new Slider(right, y0 + dy, colW, 0, 2, c.proximityVolume, v -> Slider.percent("Zbliżeniowe", v), v -> {
			c.proximityVolume = (float) v;
			apply();
		}));
		addRenderableWidget(new Slider(right, y0 + dy * 2, colW, 0, 2, c.groupVolume, v -> Slider.percent("Grupa", v), v -> {
			c.groupVolume = (float) v;
			apply();
		}));
		addRenderableWidget(new Slider(right, y0 + dy * 3, colW, 0, 2, c.privateVolume, v -> Slider.percent("Rozmowa prywatna", v), v -> {
			c.privateVolume = (float) v;
			apply();
		}));
		addRenderableWidget(new Slider(right, y0 + dy * 4, colW, 0, 4, c.micGain, v -> Slider.percent("Wzmocnienie mikr.", v), v -> {
			c.micGain = (float) v;
			apply();
		}));
		addRenderableWidget(new Slider(right, y0 + dy * 5, colW, -100, 0, c.noiseGateDb,
				v -> v <= -99 ? "Bramka szumów: WYŁ" : "Bramka szumów: " + Math.round(v) + " dB", v -> {
					c.noiseGateDb = (float) v;
					apply();
				}));
		meterX = right;
		meterY = y0 + dy * 6 + 6;
		meterW = colW;

		int by = y0 + dy * 7 + 2;
		hintY = by + 24;
		addRenderableWidget(Button.builder(Component.literal("Gracze…"), b -> minecraft.gui.setScreen(new PlayersScreen(this)))
				.bounds(left, by, colW, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Gotowe"), b -> onClose()).bounds(right, by, colW, 20).build());
	}

	private static String modeLabel(Config c) {
		return c.pushToTalk ? "Tryb: przytrzymaj klawisz" : "Tryb: aktywacja głosem";
	}

	private String testLabel() {
		AudioEngine a = audio();
		return "Test mikrofonu: " + onOff(a != null && a.loopback);
	}

	private Button deviceButton(int x, int y, int w, String what, boolean mic) {
		Config c = GadaczClient.get().config();
		return Button.builder(Component.literal(deviceLabel(what, mic ? c.micDevice : c.speakerDevice)), b -> {
			List<String> list = new ArrayList<>();
			list.add("");
			list.addAll(mic ? AudioEngine.microphones() : AudioEngine.speakers());
			String cur = mic ? c.micDevice : c.speakerDevice;
			int i = list.indexOf(cur);
			String next = list.get((i + 1) % list.size());
			if (mic) c.micDevice = next;
			else c.speakerDevice = next;
			save(b, deviceLabel(what, next));
		}).bounds(x, y, w, 20).build();
	}

	private String deviceLabel(String what, String dev) {
		String name = dev.isEmpty() ? "domyślny" : dev;
		String full = what + ": " + name;
		while (font.width(full) > 140 && full.length() > 8) full = full.substring(0, full.length() - 2);
		return full.equals(what + ": " + name) ? full : full + "…";
	}

	private void save(Button b, String label) {
		b.setMessage(Component.literal(label));
		apply();
	}

	private static void apply() {
		GadaczClient mod = GadaczClient.get();
		mod.config().save();
		mod.applyAudioSettings();
	}

	private static AudioEngine audio() {
		Voice v = GadaczClient.get().voice();
		return v == null ? null : v.audio();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		super.extractRenderState(g, mouseX, mouseY, a);
		g.centeredText(font, title, width / 2, 12, 0xFFFFFFFF);
		GadaczClient mod = GadaczClient.get();
		Voice v = mod.voice();
		String status;
		if (v == null || v.net() == null) {
			status = "Wejdź do świata, aby połączyć się z innymi.";
		} else {
			status = "Przekaźniki: " + v.net().connectedBrokers() + "/" + v.net().totalBrokers()
					+ "   Gracze z modem: " + v.net().peers().size();
		}
		g.centeredText(font, status, width / 2, 24, 0xFFAAAAAA);

		// wskaźnik poziomu mikrofonu z zaznaczonym progiem bramki
		AudioEngine au = audio();
		g.fill(meterX, meterY, meterX + meterW, meterY + 8, 0xFF202020);
		if (au != null) {
			float lvl = Math.max(0, Math.min(1, (au.levelDb + 100) / 100f));
			int color = au.gateOpen ? 0xFF55FF55 : 0xFF777777;
			g.fill(meterX, meterY, meterX + (int) (meterW * lvl), meterY + 8, color);
			float th = Math.max(0, Math.min(1, (mod.config().noiseGateDb + 100) / 100f));
			int tx = meterX + (int) (meterW * th);
			g.fill(tx, meterY - 2, tx + 1, meterY + 10, 0xFFFF5555);
			if (au.micError != null) {
				g.text(font, "Brak mikrofonu – wybierz inny", meterX + 2, meterY, 0xFFFF5555, true);
			}
		}
		if (hintY + 10 <= height) {
			g.centeredText(font, "V – mów, G – krzycz, kucanie – szept, M – wycisz", width / 2, hintY, 0xFF888888);
		}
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
}
