package pl.vsake.gadacz.gui;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import pl.vsake.gadacz.GadaczClient;

/** Wspólny wygląd Gadacza: kolory, panel, przełączniki, wskaźnik poziomu, ikony. */
public final class Theme {
	public static final int ACCENT = 0xFF2FB6C0;
	public static final int ACCENT_DARK = 0xFF16707A;
	public static final int PANEL = 0xE0101317;
	public static final int PANEL_HEADER = 0xF0182027;
	public static final int ROW = 0x40FFFFFF;
	public static final int ROW_ALT = 0x20FFFFFF;
	public static final int TEXT = 0xFFFFFFFF;
	public static final int TEXT_DIM = 0xFFA0A8B0;
	public static final int GOOD = 0xFF5BE36E;
	public static final int WARN = 0xFFFFC145;
	public static final int BAD = 0xFFFF5A5A;
	public static final int INFO = 0xFF5FD4E6;

	public static final Identifier ICON_MIC = icon("mic");
	public static final Identifier ICON_TALK = icon("mic_talk");
	public static final Identifier ICON_MIC_OFF = icon("mic_off");
	public static final Identifier ICON_DEAF = icon("deaf");
	public static final Identifier ICON_GROUP = icon("group");
	public static final Identifier ICON_CALL = icon("call");

	private Theme() {}

	private static Identifier icon(String name) {
		return Identifier.fromNamespaceAndPath(GadaczClient.MOD_ID, "textures/gui/" + name + ".png");
	}

	/** Ikona 16×16 narysowana w rozmiarze size×size. */
	public static void icon(GuiGraphicsExtractor g, Identifier icon, int x, int y, int size) {
		g.blit(RenderPipelines.GUI_TEXTURED, icon, x, y, 0, 0, size, size, 16, 16, 16, 16);
	}

	/** Prostokąt z "zaokrąglonymi" rogami (ścięte piksele). */
	public static void rounded(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
		g.fill(x0 + 1, y0, x1 - 1, y1, color);
		g.fill(x0, y0 + 1, x0 + 1, y1 - 1, color);
		g.fill(x1 - 1, y0 + 1, x1, y1 - 1, color);
	}

	/** Panel z nagłówkiem i akcentem u góry. */
	public static void panel(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int headerH) {
		rounded(g, x0 - 1, y0 - 1, x1 + 1, y1 + 1, 0xFF000000);
		rounded(g, x0, y0, x1, y1, PANEL);
		g.fill(x0, y0, x1, y0 + headerH, PANEL_HEADER);
		g.fillGradient(x0, y0, x1, y0 + 2, ACCENT, ACCENT_DARK);
		g.fill(x0, y0 + headerH, x1, y0 + headerH + 1, 0x60FFFFFF);
	}

	/** Kolorowa kropka statusu. */
	public static void dot(GuiGraphicsExtractor g, int x, int y, int color) {
		g.fill(x + 1, y, x + 4, y + 5, color);
		g.fill(x, y + 1, x + 5, y + 4, color);
	}

	/** Etykieta przełącznika: "Nazwa: WŁ" (zielone) / "WYŁ" (czerwone). */
	public static Component toggle(String name, boolean on) {
		return Component.literal(name + ": ").append(on
				? Component.literal("WŁ").withStyle(ChatFormatting.GREEN)
				: Component.literal("WYŁ").withStyle(ChatFormatting.RED));
	}

	public static MutableComponent colored(String text, int argb) {
		return Component.literal(text).withStyle(s -> s.withColor(argb & 0xFFFFFF));
	}

	/**
	 * Wskaźnik poziomu mikrofonu: segmenty zielone/żółte/czerwone, kreska progu bramki szumów.
	 * @param level 0..1, @param threshold 0..1 (albo <0, gdy brak)
	 */
	public static void meter(GuiGraphicsExtractor g, int x, int y, int w, int h, float level, float threshold, boolean open) {
		g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF000000);
		g.fill(x, y, x + w, y + h, 0xFF1C2228);
		int segW = 3;
		int segs = w / (segW + 1);
		int lit = Math.round(level * segs);
		for (int i = 0; i < segs; i++) {
			int sx = x + i * (segW + 1) + 1;
			float pos = i / (float) segs;
			int col = pos < 0.6f ? GOOD : pos < 0.85f ? WARN : BAD;
			if (i >= lit) col = 0xFF2E363E;
			else if (!open) col = 0xFF6E7880;
			g.fill(sx, y + 1, sx + segW, y + h - 1, col);
		}
		if (threshold >= 0) {
			int tx = x + Math.round(w * threshold);
			g.fill(tx, y - 2, tx + 1, y + h + 2, 0xFFFFFFFF);
		}
	}

	private static final int[] FACE_COLORS = {0xFF3B6EA8, 0xFF8A4FA3, 0xFF2E8B6E, 0xFFB5651D, 0xFFA83B5B, 0xFF4F7F2E, 0xFF2F8FA8, 0xFF7A6A2E};

	/** Twarz gracza, a gdy skórka nieznana – kolorowy kwadrat z pierwszą literą nicku. */
	public static void face(GuiGraphicsExtractor g, Font font, PlayerInfo info, String name, int x, int y, int size) {
		if (info != null) {
			PlayerFaceExtractor.extractRenderState(g, info.getSkin(), x, y, size);
			return;
		}
		int c = FACE_COLORS[Math.floorMod(name.hashCode(), FACE_COLORS.length)];
		g.fill(x, y, x + size, y + size, c);
		g.fill(x, y + size - Math.max(1, size / 8), x + size, y + size, 0x40000000);
		if (size >= 9 && !name.isEmpty()) {
			String s = name.substring(0, 1).toUpperCase();
			g.text(font, s, x + (size - font.width(s)) / 2 + 1, y + (size - 7) / 2, 0xFFFFFFFF, false);
		}
	}

	/** Zawija tekst do szerokości (po słowach). */
	public static java.util.List<String> wrap(Font font, String s, int width) {
		java.util.List<String> out = new java.util.ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : s.split(" ")) {
			String test = line.isEmpty() ? word : line + " " + word;
			if (font.width(test) <= width || line.isEmpty()) {
				line.setLength(0);
				line.append(test);
			} else {
				out.add(line.toString());
				line.setLength(0);
				line.append(word);
			}
		}
		if (!line.isEmpty()) out.add(line.toString());
		return out;
	}

	/** Tekst przycięty do szerokości, z "…". */
	public static String fit(Font font, String s, int width) {
		if (font.width(s) <= width) return s;
		String t = s;
		while (t.length() > 1 && font.width(t + "…") > width) t = t.substring(0, t.length() - 1);
		return t + "…";
	}
}
