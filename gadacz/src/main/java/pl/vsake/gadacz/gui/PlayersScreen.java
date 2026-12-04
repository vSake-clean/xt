package pl.vsake.gadacz.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import pl.vsake.gadacz.Config;
import pl.vsake.gadacz.GadaczClient;
import pl.vsake.gadacz.Voice;
import pl.vsake.gadacz.net.Peer;

/** Lista graczy z modem: wycisz, głośność każdego z osobna, zadzwoń. */
public final class PlayersScreen extends Screen {
	private static final int ROWS = 6;
	private static final int ROW_H = 26;
	private final Screen parent;
	private final List<Peer> shown = new ArrayList<>();
	private int page;
	private int listX;
	private int listY;
	private int lastCount = -1;

	public PlayersScreen(Screen parent) {
		super(Component.literal("Gadacz – gracze"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		Voice v = GadaczClient.get().voice();
		Config c = GadaczClient.get().config();
		shown.clear();
		List<Peer> all = new ArrayList<>();
		if (v != null && v.net() != null) all.addAll(v.net().peers());
		all.sort(Comparator.comparing(p -> p.name.toLowerCase()));
		lastCount = all.size();
		int pages = Math.max(1, (all.size() + ROWS - 1) / ROWS);
		page = Math.min(page, pages - 1);
		int from = page * ROWS;
		for (int i = from; i < Math.min(all.size(), from + ROWS); i++) shown.add(all.get(i));

		int rowW = 360;
		listX = width / 2 - rowW / 2;
		listY = 40;
		for (int i = 0; i < shown.size(); i++) {
			Peer p = shown.get(i);
			int y = listY + i * ROW_H;
			int x = listX + 130;
			addRenderableWidget(Button.builder(Component.literal(c.isMuted(p.uuid) ? "Odcisz" : "Wycisz"), b -> {
				boolean m = !c.isMuted(p.uuid);
				if (m) c.mutedPlayers.put(p.uuid.toString(), true);
				else c.mutedPlayers.remove(p.uuid.toString());
				c.save();
				b.setMessage(Component.literal(m ? "Odcisz" : "Wycisz"));
			}).bounds(x, y, 56, 20).build());
			addRenderableWidget(new Slider(x + 60, y, 110, 0, 2, c.volumeOf(p.uuid), val -> Slider.percent("Głośność", val), val -> {
				if (Math.abs(val - 1) < 0.02) c.playerVolume.remove(p.uuid.toString());
				else c.playerVolume.put(p.uuid.toString(), (float) val);
				c.save();
			}));
			boolean inCall = v != null && p.uuid.equals(v.callPartner());
			addRenderableWidget(Button.builder(Component.literal(inCall ? "Rozłącz" : "Zadzwoń"), b -> {
				Voice vv = GadaczClient.get().voice();
				if (vv == null) return;
				if (p.uuid.equals(vv.callPartner())) vv.hangup();
				else vv.call(p.name);
				onClose();
			}).bounds(x + 174, y, 56, 20).build());
		}

		int by = listY + ROWS * ROW_H + 10;
		Button prev = addRenderableWidget(Button.builder(Component.literal("<"), b -> {
			page--;
			rebuildWidgets();
		}).bounds(width / 2 - 155, by, 20, 20).build());
		prev.active = page > 0;
		Button next = addRenderableWidget(Button.builder(Component.literal(">"), b -> {
			page++;
			rebuildWidgets();
		}).bounds(width / 2 - 130, by, 20, 20).build());
		next.active = page < pages - 1;
		addRenderableWidget(Button.builder(Component.literal("Wróć"), b -> onClose()).bounds(width / 2 + 5, by, 150, 20).build());
	}

	@Override
	public void tick() {
		Voice v = GadaczClient.get().voice();
		int count = v == null || v.net() == null ? 0 : v.net().peers().size();
		if (count != lastCount) rebuildWidgets();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		super.extractRenderState(g, mouseX, mouseY, a);
		g.centeredText(font, title, width / 2, 12, 0xFFFFFFFF);
		Voice v = GadaczClient.get().voice();
		if (shown.isEmpty()) {
			g.centeredText(font, "Nikt w pobliżu nie ma moda Gadacz (albo jeszcze się łączy).", width / 2, listY + 20, 0xFFAAAAAA);
			return;
		}
		for (int i = 0; i < shown.size(); i++) {
			Peer p = shown.get(i);
			int y = listY + i * ROW_H;
			boolean speaking = v != null && v.audio() != null && v.audio().isSpeaking(p.uuid);
			g.text(font, (speaking ? "● " : "") + p.name, listX, y + 1, speaking ? 0xFF55FF55 : 0xFFFFFFFF, true);
			String link = switch (p.link()) {
				case DIRECT -> "bezpośrednio";
				case RELAY -> "przez przekaźnik";
				case CONNECTING -> "łączenie…";
			};
			String ver = p.verified == null ? "" : p.verified ? " ✔" : " (niezweryf.)";
			g.text(font, link + ver, listX, y + 11, 0xFF888888, true);
		}
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
