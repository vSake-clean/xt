package pl.vsake.gadacz.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.resources.Identifier;
import pl.vsake.gadacz.Config;
import pl.vsake.gadacz.GadaczClient;
import pl.vsake.gadacz.Voice;
import pl.vsake.gadacz.audio.AudioEngine;
import pl.vsake.gadacz.net.Peer;

/** Wskaźnik na ekranie: czy mówisz, wyciszenie, grupa, rozmowa, zaproszenie, kto mówi. */
public final class Hud implements HudElement {
	private static final int LINE = 11;
	private final GadaczClient mod;

	public Hud(GadaczClient mod) {
		this.mod = mod;
	}

	/** Jedna linijka wskaźnika: ikona (albo twarz gracza) i tekst. */
	public record Line(Identifier icon, UUID face, String text, int color) {}

	/** Lista linijek do pokazania (osobno, żeby dało się ją testować). */
	public static List<Line> lines(Voice v, Config c, long now) {
		List<Line> out = new ArrayList<>();
		AudioEngine a = v.audio();
		if (c.deafened) {
			out.add(new Line(Theme.ICON_DEAF, null, "Wyciszony całkowicie", Theme.BAD));
		} else if (c.micMuted) {
			out.add(new Line(Theme.ICON_MIC_OFF, null, "Mikrofon wyciszony", Theme.BAD));
		} else if (a != null && a.micError != null) {
			out.add(new Line(Theme.ICON_MIC_OFF, null, "Brak mikrofonu", Theme.WARN));
		} else if (a != null && a.transmitting) {
			String where = "";
			if (v.callPartner() != null) where = " · rozmowa";
			else if (v.groupName() != null) where = " · grupa";
			else if ((v.micFlags & Voice.FLAG_SHOUT) != 0) where = " · krzyk";
			else if ((v.micFlags & Voice.FLAG_WHISPER) != 0) where = " · szept";
			out.add(new Line(Theme.ICON_TALK, null, "Mówisz" + where, Theme.GOOD));
		} else if (!c.pushToTalk) {
			out.add(new Line(Theme.ICON_MIC, null, "Aktywacja głosem", Theme.TEXT_DIM));
		}
		if (v.callPartner() != null) {
			out.add(new Line(Theme.ICON_CALL, null, "Rozmowa: " + name(v, v.callPartner()), Theme.WARN));
		} else if (v.groupName() != null) {
			out.add(new Line(Theme.ICON_GROUP, null, "Grupa: " + v.groupName() + " (" + (v.groupMembers().size() + 1) + ")", Theme.INFO));
		}
		if (v.incomingInvite() != null) {
			boolean blink = (now / 500) % 2 == 0;
			out.add(new Line(Theme.ICON_CALL, null, name(v, v.incomingInvite()) + " dzwoni! (B → Grupa)", blink ? Theme.WARN : 0xFFFFE9A8));
		} else if (v.outgoingInvite() != null) {
			out.add(new Line(Theme.ICON_CALL, null, "Dzwonię do " + name(v, v.outgoingInvite()) + "…", Theme.TEXT_DIM));
		}
		if (c.doNotDisturb) out.add(new Line(null, null, "Nie przeszkadzać", Theme.TEXT_DIM));
		if (c.hudShowSpeakers && a != null && v.net() != null) {
			int shown = 0;
			for (Peer p : v.net().peers()) {
				if (!a.isSpeaking(p.uuid) || c.isMuted(p.uuid)) continue;
				if (shown++ >= 5) break;
				out.add(new Line(null, p.uuid, p.name, Theme.TEXT));
			}
		}
		return out;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		Voice v = mod.voice();
		Config c = mod.config();
		if (v == null || !c.hudEnabled || mc.gui.hud.isHidden() || mc.getDebugOverlay().showDebugScreen()) return;
		List<Line> lines = lines(v, c, System.currentTimeMillis());
		if (lines.isEmpty()) return;
		Font font = mc.font;
		int w = 0;
		for (Line l : lines) w = Math.max(w, font.width(l.text()) + (l.icon() != null ? 11 : l.face() != null ? 13 : 0));
		int boxW = w + 8;
		int boxH = lines.size() * LINE + 5;
		int sw = g.guiWidth();
		int sh = g.guiHeight();
		int corner = c.hudCorner;
		int x = (corner == 1 || corner == 3) ? sw - boxW - 4 : 4;
		int y = (corner >= 2) ? sh - boxH - 52 : 4;
		Theme.rounded(g, x, y, x + boxW, y + boxH, 0x90000000);
		g.fill(x, y + 1, x + 1, y + boxH - 1, Theme.ACCENT);
		var conn = mc.getConnection();
		int ly = y + 3;
		for (Line l : lines) {
			int tx = x + 5;
			if (l.icon() != null) {
				Theme.icon(g, l.icon(), tx, ly, 9);
				tx += 11;
			} else if (l.face() != null) {
				PlayerInfo info = conn == null ? null : conn.getPlayerInfo(l.face());
				// zielona ramka = ten gracz właśnie mówi
				g.fill(tx, ly - 1, tx + 11, ly + 10, Theme.GOOD);
				Theme.face(g, font, info, l.text(), tx + 1, ly, 9);
				tx += 13;
			}
			g.text(font, l.text(), tx, ly + 1, l.color(), true);
			ly += LINE;
		}
	}

	private static String name(Voice v, UUID id) {
		Peer p = v.net() == null ? null : v.net().peer(id);
		return p != null ? p.name : "?";
	}
}
