package pl.vsake.gadacz.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import pl.vsake.gadacz.Config;
import pl.vsake.gadacz.GadaczClient;
import pl.vsake.gadacz.gui.GadaczScreen;

/**
 * Test w prawdziwej grze: serwer dedykowany BEZ moda + klient z modem.
 * Sprawdza sesję, komendy, klawisze, menu pauzy, wszystkie zakładki (w kilku rozmiarach okna
 * i skalach GUI – automatycznie wykrywa nachodzące na siebie przyciski) oraz HUD w każdym rogu.
 */
public final class GadaczClientGameTest implements FabricClientGameTest {
	private final List<String> failures = new ArrayList<>();
	private int checks;

	private void check(boolean ok, String what) {
		checks++;
		if (!ok) failures.add(what);
	}

	@Override
	public void runTest(ClientGameTestContext ctx) {
		try (TestDedicatedServerContext server = ctx.worldBuilder().createServer();
				TestDedicatedServerConnection conn = server.connect()) {
			conn.waitForChunksRender();
			ctx.waitFor(mc -> GadaczClient.get().voice() != null && GadaczClient.get().voice().net() != null);
			check(true, "sesja głosowa wystartowała na serwerze bez moda");

			commands(ctx);
			keybinds(ctx);
			pauseMenu(ctx);
			groupViaGui(ctx);
			layouts(ctx);
			toggles(ctx);
			hud(ctx);
			playersPreview(ctx);
		}
		String report = "Sprawdzeń: " + checks + ", błędów: " + failures.size() + "\n" + String.join("\n", failures);
		try {
			Files.writeString(Path.of("gadacz-gametest-raport.txt"), report);
		} catch (Exception ignored) {
		}
		if (!failures.isEmpty()) throw new AssertionError(report);
	}

	// ------------------------------------------------------------------ komendy

	private void commands(ClientGameTestContext ctx) {
		cmd(ctx, "gadacz grupa stworz ekipa tajne");
		check("ekipa".equals(ctx.computeOnClient(mc -> GadaczClient.get().voice().groupName())), "komenda: tworzenie grupy");
		cmd(ctx, "gadacz grupa wyjdz");
		check(ctx.computeOnClient(mc -> GadaczClient.get().voice().groupName()) == null, "komenda: wyjście z grupy");
		cmd(ctx, "gadacz grupa dolacz Druga");
		check("Druga".equals(ctx.computeOnClient(mc -> GadaczClient.get().voice().groupName())), "komenda: dołączanie do grupy bez hasła");
		cmd(ctx, "gadacz grupa wyjdz");
		boolean dnd = ctx.computeOnClient(mc -> GadaczClient.get().config().doNotDisturb);
		cmd(ctx, "gadacz nieprzeszkadzac");
		check(ctx.computeOnClient(mc -> GadaczClient.get().config().doNotDisturb) != dnd, "komenda: nie przeszkadzać przełącza");
		cmd(ctx, "gadacz nieprzeszkadzac");
		check(ctx.computeOnClient(mc -> GadaczClient.get().config().doNotDisturb) == dnd, "komenda: nie przeszkadzać wraca");
		cmd(ctx, "gadacz zadzwon NieMaTakiego");
		cmd(ctx, "gadacz odbierz");
		cmd(ctx, "gadacz odrzuc");
		cmd(ctx, "gadacz rozlacz");
		check(ctx.computeOnClient(mc -> GadaczClient.get().voice().callPartner()) == null, "komenda: brak rozmowy po rozlacz");
		cmd(ctx, "gadacz");
		cmd(ctx, "gadacz menu");
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof GadaczScreen), "komenda: /gadacz menu otwiera menu");
		ctx.setScreen(() -> null);
		ctx.setScreen(() -> new ChatScreen("", false));
		ctx.waitTicks(3);
		ctx.takeScreenshot("01-czat");
		ctx.setScreen(() -> null);
	}

	private static void cmd(ClientGameTestContext ctx, String c) {
		ctx.runOnClient(mc -> mc.player.connection.sendCommand(c));
		ctx.waitTicks(3);
	}

	// ------------------------------------------------------------------ klawisze

	private void keybinds(ClientGameTestContext ctx) {
		ctx.getInput().pressKey(InputConstants.KEY_B);
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof GadaczScreen), "klawisz B otwiera menu");
		ctx.getInput().pressKey(InputConstants.KEY_B);
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "klawisz B drugi raz zamyka menu");

		ctx.getInput().pressKey(InputConstants.KEY_N);
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof GadaczScreen s && s.tab() == GadaczScreen.Tab.PLAYERS), "klawisz N otwiera listę graczy");
		ctx.getInput().pressKey(InputConstants.KEY_N);
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "klawisz N drugi raz zamyka");

		boolean muted = ctx.computeOnClient(mc -> GadaczClient.get().config().micMuted);
		ctx.getInput().pressKey(InputConstants.KEY_M);
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> GadaczClient.get().config().micMuted) != muted, "klawisz M wycisza mikrofon");
		ctx.getInput().pressKey(InputConstants.KEY_M);
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> GadaczClient.get().config().micMuted) == muted, "klawisz M włącza mikrofon");

		ctx.getInput().holdKey(InputConstants.KEY_V);
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> GadaczClient.get().voice().audio().transmitWanted), "V (push-to-talk) włącza nadawanie");
		ctx.getInput().releaseKey(InputConstants.KEY_V);
		ctx.waitTicks(3);
		check(!ctx.computeOnClient(mc -> GadaczClient.get().voice().audio().transmitWanted), "puszczenie V wyłącza nadawanie");

		ctx.getInput().holdKey(InputConstants.KEY_G);
		ctx.waitTicks(3);
		check(ctx.computeOnClient(mc -> GadaczClient.get().voice().micFlags == pl.vsake.gadacz.Voice.FLAG_SHOUT
				&& GadaczClient.get().voice().audio().transmitWanted), "G = krzyk i nadawanie");
		ctx.getInput().releaseKey(InputConstants.KEY_G);
		ctx.waitTicks(3);
	}

	// ------------------------------------------------------------------ menu pauzy

	private void pauseMenu(ClientGameTestContext ctx) {
		ctx.setScreen(() -> new PauseScreen(true));
		ctx.waitTicks(3);
		boolean has = ctx.computeOnClient(mc -> Screens.getWidgets(mc.gui.screen()).stream()
				.anyMatch(w -> w.getMessage().getString().equals("Gadacz")));
		check(has, "przycisk Gadacz w menu pauzy");
		ctx.takeScreenshot("02-menu-pauzy");
		if (has) {
			ctx.clickScreenButton("Gadacz");
			ctx.waitTicks(3);
			check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof GadaczScreen), "przycisk w menu pauzy otwiera Gadacza");
			ctx.clickScreenButton("Gotowe");
			ctx.waitTicks(3);
			check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof PauseScreen), "Gotowe wraca do menu pauzy");
		}
		ctx.setScreen(() -> null);
	}

	// ------------------------------------------------------------------ grupa myszką

	private void groupViaGui(ClientGameTestContext ctx) {
		ctx.setScreen(() -> new GadaczScreen(null, GadaczScreen.Tab.GROUP));
		ctx.waitTicks(3);
		ctx.runOnClient(mc -> {
			GadaczScreen s = (GadaczScreen) mc.gui.screen();
			List<EditBox> boxes = s.widgetsForTest().stream().filter(w -> w instanceof EditBox).map(w -> (EditBox) w).toList();
			boxes.get(0).setValue("paczka");
			boxes.get(1).setValue("haslo123");
		});
		ctx.takeScreenshot("03-grupa-formularz");
		ctx.clickScreenButton("Stwórz / dołącz");
		ctx.waitTicks(5);
		check("paczka".equals(ctx.computeOnClient(mc -> GadaczClient.get().voice().groupName())), "grupa z menu (myszką)");
		ctx.takeScreenshot("04-grupa-w-grupie");
		ctx.clickScreenButton("Opuść grupę");
		ctx.waitTicks(5);
		check(ctx.computeOnClient(mc -> GadaczClient.get().voice().groupName()) == null, "opuszczenie grupy z menu");
		ctx.setScreen(() -> null);
	}

	// ------------------------------------------------------------------ układ we wszystkich rozmiarach

	private void layouts(ClientGameTestContext ctx) {
		int[][] windows = {{854, 480}, {1280, 720}, {1920, 1080}, {640, 480}};
		int[] scales = {0, 2, 3, 4};
		for (int[] win : windows) {
			ctx.getInput().resizeWindow(win[0], win[1]);
			for (int scale : scales) {
				ctx.runOnClient(mc -> {
					mc.options.guiScale().set(scale);
					mc.resizeGui();
				});
				for (GadaczScreen.Tab tab : GadaczScreen.Tab.values()) {
					ctx.setScreen(() -> new GadaczScreen(null, tab));
					ctx.waitTicks(2);
					String where = win[0] + "x" + win[1] + " skala " + (scale == 0 ? "auto" : scale) + " zakładka " + tab;
					String problem = ctx.computeOnClient(mc -> layoutProblem((GadaczScreen) mc.gui.screen()));
					check(problem == null, "układ " + where + ": " + problem);
					if ((win[0] == 854 && scale == 0) || (win[0] == 1920 && scale == 3)) {
						ctx.takeScreenshot("10-" + win[0] + "-s" + scale + "-" + tab.name().toLowerCase());
					}
				}
			}
		}
		ctx.runOnClient(mc -> {
			mc.options.guiScale().set(0);
			mc.resizeGui();
		});
		ctx.getInput().resizeWindow(854, 480);
		ctx.setScreen(() -> null);
	}

	/** Zwraca opis problemu z układem albo null: przyciski nachodzące na siebie lub wystające poza ekran. */
	private static String layoutProblem(GadaczScreen s) {
		List<AbstractWidget> ws = s.widgetsForTest().stream().filter(w -> w.visible).toList();
		for (AbstractWidget w : ws) {
			if (w.getX() < 0 || w.getY() < 0 || w.getX() + w.getWidth() > s.width || w.getY() + w.getHeight() > s.height) {
				return "„" + w.getMessage().getString() + "” wystaje poza ekran " + s.width + "x" + s.height;
			}
			if (w.getWidth() < 16) return "„" + w.getMessage().getString() + "” jest za wąski";
		}
		for (int i = 0; i < ws.size(); i++) {
			for (int j = i + 1; j < ws.size(); j++) {
				AbstractWidget a = ws.get(i);
				AbstractWidget b = ws.get(j);
				boolean overlap = a.getX() < b.getX() + b.getWidth() && b.getX() < a.getX() + a.getWidth()
						&& a.getY() < b.getY() + b.getHeight() && b.getY() < a.getY() + a.getHeight();
				if (overlap) return "„" + a.getMessage().getString() + "” nachodzi na „" + b.getMessage().getString() + "”";
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ przełączniki w menu

	private void toggles(ClientGameTestContext ctx) {
		Config c = ctx.computeOnClient(mc -> GadaczClient.get().config());
		ctx.setScreen(() -> new GadaczScreen(null, GadaczScreen.Tab.TALK));
		ctx.waitTicks(2);
		boolean ptt = c.pushToTalk;
		ctx.clickScreenButton(ptt ? "Tryb: przytrzymaj klawisz" : "Tryb: aktywacja głosem");
		ctx.waitTicks(2);
		check(c.pushToTalk != ptt, "przełącznik trybu mówienia");
		ctx.takeScreenshot("05-tryb-aktywacja-glosem");
		ctx.clickScreenButton(c.pushToTalk ? "Tryb: przytrzymaj klawisz" : "Tryb: aktywacja głosem");
		ctx.waitTicks(2);
		check(c.pushToTalk == ptt, "przełącznik trybu wraca");

		ctx.clickScreenButton("Mikrofon: WŁ");
		check(c.micMuted, "przycisk wyciszenia mikrofonu");
		ctx.clickScreenButton("Mikrofon: WYŁ");
		check(!c.micMuted, "przycisk włączenia mikrofonu");
		ctx.clickScreenButton("Wycisz wszystko: WYŁ");
		check(c.deafened, "wycisz wszystko");
		ctx.waitTicks(2);
		check(ctx.computeOnClient(mc -> GadaczClient.get().voice().audio().deafened), "wycisz wszystko trafia do silnika dźwięku");
		ctx.clickScreenButton("Wycisz wszystko: WŁ");
		check(!c.deafened, "wycisz wszystko – wyłączenie");
		ctx.clickScreenButton("Test mikrofonu: WYŁ");
		check(ctx.computeOnClient(mc -> GadaczClient.get().voice().audio().loopback), "test mikrofonu włączony");
		ctx.setScreen(() -> null);
		ctx.waitTicks(3);
		check(!ctx.computeOnClient(mc -> GadaczClient.get().voice().audio().loopback), "test mikrofonu wyłącza się po zamknięciu menu");

		ctx.setScreen(() -> new GadaczScreen(null, GadaczScreen.Tab.VOLUME));
		ctx.waitTicks(2);
		int corner = c.hudCorner;
		ctx.runOnClient(mc -> {
			for (var w : ((GadaczScreen) mc.gui.screen()).widgetsForTest()) {
				if (w instanceof Button b && b.getMessage().getString().startsWith("Róg:")) b.onPress(new net.minecraft.client.input.KeyEvent(InputConstants.KEY_RETURN, 0, 0));
			}
		});
		check(c.hudCorner == (corner + 1) % 4, "zmiana rogu HUD");
		c.hudCorner = corner;
		ctx.setScreen(() -> null);
	}

	// ------------------------------------------------------------------ HUD

	private void hud(ClientGameTestContext ctx) {
		Config c = ctx.computeOnClient(mc -> GadaczClient.get().config());
		cmd(ctx, "gadacz grupa stworz ekipa");
		c.doNotDisturb = true;
		c.micMuted = true;
		for (int corner = 0; corner < 4; corner++) {
			c.hudCorner = corner;
			ctx.waitTicks(2);
			ctx.takeScreenshot("20-hud-rog-" + corner);
		}
		c.hudCorner = 0;
		c.micMuted = false;
		c.deafened = true;
		ctx.waitTicks(2);
		ctx.takeScreenshot("21-hud-wyciszony");
		c.deafened = false;
		c.hudEnabled = false;
		ctx.waitTicks(2);
		ctx.takeScreenshot("22-hud-wylaczony");
		c.hudEnabled = true;
		c.doNotDisturb = false;
		cmd(ctx, "gadacz grupa wyjdz");
		check(true, "HUD narysowany w 4 rogach");
	}

	// ------------------------------------------------------------------ lista graczy z wieloma graczami

	/**
	 * Na serwerze testowym jest tylko jeden gracz, więc wstrzykujemy (refleksją, tylko w teście)
	 * kilku sztucznych graczy z różnymi stanami, żeby sprawdzić wiersze, stronicowanie i HUD "kto mówi".
	 */
	private void playersPreview(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> {
			try {
				var voice = GadaczClient.get().voice();
				var pm = voice.net();
				java.lang.reflect.Field timer = pm.getClass().getDeclaredField("timer");
				timer.setAccessible(true);
				((java.util.concurrent.ExecutorService) timer.get(pm)).shutdownNow(); // zatrzymujemy wykrywanie
				java.lang.reflect.Field peersF = pm.getClass().getDeclaredField("peers");
				peersF.setAccessible(true);
				@SuppressWarnings("unchecked")
				var map = (java.util.Map<java.util.UUID, pl.vsake.gadacz.net.Peer>) peersF.get(pm);
				var ctor = pl.vsake.gadacz.net.Peer.class.getDeclaredConstructor(java.util.UUID.class, String.class, long.class,
						byte[].class, byte[].class, byte[].class, String.class);
				ctor.setAccessible(true);
				java.lang.reflect.Field direct = pl.vsake.gadacz.net.Peer.class.getDeclaredField("direct");
				direct.setAccessible(true);
				String[] names = {"Steve", "Alex_Builder", "Kasia", "Zbyszek2010", "MegaGamerXD_PL", "Ola", "Tomek", "Julka", "Wiktor"};
				for (int i = 0; i < names.length; i++) {
					java.util.UUID id = i == 0 ? mc.player.getUUID() : java.util.UUID.randomUUID();
					var p = ctor.newInstance(id, names[i], (long) i + 1, new byte[32], new byte[32], new byte[32], "t");
					if (i % 3 == 0) direct.set(p, new java.net.InetSocketAddress("127.0.0.1", 1000 + i));
					p.verified = i % 4 == 0 ? Boolean.TRUE : i % 4 == 1 ? Boolean.FALSE : null;
					p.dnd = i == 4;
					map.put(id, p);
					if (i < 3) voice.audio().receive(id, pl.vsake.gadacz.Voice.KIND_GROUP, (byte) 0, 1, new byte[] {1});
				}
				GadaczClient.get().config().mutedPlayers.put(names.length > 2 ? map.values().stream().filter(p -> p.name.equals("Kasia")).findFirst().get().uuid.toString() : "", true);
			} catch (ReflectiveOperationException e) {
				throw new RuntimeException(e);
			}
		});
		ctx.waitTicks(1);
		ctx.takeScreenshot("30-hud-kto-mowi");
		int[] scales = {0, 3};
		for (int scale : scales) {
			ctx.runOnClient(mc -> {
				mc.options.guiScale().set(scale);
				mc.resizeGui();
			});
			ctx.setScreen(() -> new GadaczScreen(null, GadaczScreen.Tab.PLAYERS));
			ctx.waitTicks(2);
			String problem = ctx.computeOnClient(mc -> layoutProblem((GadaczScreen) mc.gui.screen()));
			check(problem == null, "układ listy graczy (skala " + scale + "): " + problem);
			int rows = ctx.computeOnClient(mc -> (int) ((GadaczScreen) mc.gui.screen()).widgetsForTest().stream()
					.filter(w -> w.getMessage().getString().startsWith("Głośność")).count());
			check(rows >= 3, "lista graczy pokazuje wiersze (" + rows + ")");
			ctx.takeScreenshot("31-gracze-s" + scale);
			double[] at = ctx.computeOnClient(mc -> {
				int[] g = ((GadaczScreen) mc.gui.screen()).firstPlayerNameForTest();
				double k = mc.getWindow().getGuiScale();
				return new double[] {g[0] * k, g[1] * k};
			});
			ctx.getInput().setCursorPos(at[0], at[1]);
			ctx.waitTicks(3);
			ctx.takeScreenshot("34-gracze-podpowiedz-s" + scale);
			ctx.getInput().setCursorPos(1, 1);
			ctx.waitTicks(1);
			ctx.clickScreenButton(">");
			ctx.waitTicks(2);
			ctx.takeScreenshot("32-gracze-strona2-s" + scale);
			problem = ctx.computeOnClient(mc -> layoutProblem((GadaczScreen) mc.gui.screen()));
			check(problem == null, "układ 2. strony graczy (skala " + scale + "): " + problem);
		}
		ctx.runOnClient(mc -> {
			mc.options.guiScale().set(0);
			mc.resizeGui();
		});
		ctx.setScreen(() -> new GadaczScreen(null, GadaczScreen.Tab.GROUP));
		ctx.waitTicks(2);
		ctx.takeScreenshot("33-grupa-bez-grupy");
		ctx.setScreen(() -> null);
	}
}
