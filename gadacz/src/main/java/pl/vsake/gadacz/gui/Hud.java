package pl.vsake.gadacz.gui;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import pl.vsake.gadacz.Config;
import pl.vsake.gadacz.GadaczClient;
import pl.vsake.gadacz.Voice;
import pl.vsake.gadacz.audio.AudioEngine;

/** Mały wskaźnik w lewym górnym rogu: czy mówisz, wyciszenie, grupa, rozmowa. */
public final class Hud implements HudElement {
	private final GadaczClient mod;

	public Hud(GadaczClient mod) {
		this.mod = mod;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		Voice v = mod.voice();
		if (v == null || mc.gui.hud.isHidden() || mc.getDebugOverlay().showDebugScreen()) return;
		AudioEngine a = v.audio();
		Config c = mod.config();
		int x = 4;
		int y = 4;
		if (c.deafened) {
			g.text(mc.font, "● Wyciszony całkowicie", x, y, 0xFFFF5555, true);
			y += 10;
		} else if (c.micMuted) {
			g.text(mc.font, "● Mikrofon wyciszony", x, y, 0xFFFF5555, true);
			y += 10;
		} else if (a != null && a.micError != null) {
			g.text(mc.font, "● Brak mikrofonu", x, y, 0xFFFFAA00, true);
			y += 10;
		} else if (a != null && a.transmitting) {
			String where;
			if (v.callPartner() != null) where = " (rozmowa)";
			else if (v.groupName() != null) where = " (grupa)";
			else if ((v.micFlags & Voice.FLAG_SHOUT) != 0) where = " (krzyk)";
			else if ((v.micFlags & Voice.FLAG_WHISPER) != 0) where = " (szept)";
			else where = "";
			g.text(mc.font, "● Mówisz" + where, x, y, 0xFF55FF55, true);
			y += 10;
		} else if (!c.pushToTalk) {
			g.text(mc.font, "○ Aktywacja głosem", x, y, 0xAAAAAAAA, true);
			y += 10;
		}
		if (v.callPartner() != null) {
			g.text(mc.font, "Rozmowa: " + name(v, v.callPartner()), x, y, 0xFFFFFF55, true);
			y += 10;
		} else if (v.groupName() != null) {
			g.text(mc.font, "Grupa: " + v.groupName() + " (" + (v.groupMembers().size() + 1) + ")", x, y, 0xFF55FFFF, true);
			y += 10;
		}
		if (v.incomingInvite() != null) {
			g.text(mc.font, "Dzwoni: " + name(v, v.incomingInvite()) + " – /gadacz odbierz", x, y, 0xFFFFFF55, true);
			y += 10;
		}
		if (c.doNotDisturb) {
			g.text(mc.font, "Nie przeszkadzać", x, y, 0xFFAAAAAA, true);
		}
	}

	private static String name(Voice v, java.util.UUID id) {
		var p = v.net() == null ? null : v.net().peer(id);
		return p != null ? p.name : "?";
	}
}
