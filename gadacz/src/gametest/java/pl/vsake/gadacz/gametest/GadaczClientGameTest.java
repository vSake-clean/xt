package pl.vsake.gadacz.gametest;

import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.gui.screens.ChatScreen;
import pl.vsake.gadacz.GadaczClient;
import pl.vsake.gadacz.Voice;
import pl.vsake.gadacz.gui.PlayersScreen;
import pl.vsake.gadacz.gui.SettingsScreen;

/**
 * Test w prawdziwej grze: serwer dedykowany BEZ moda + klient z modem.
 * Sprawdza, że sesja głosowa startuje, komendy działają, a menu się rysuje.
 */
public final class GadaczClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext ctx) {
		try (TestDedicatedServerContext server = ctx.worldBuilder().createServer();
				TestDedicatedServerConnection conn = server.connect()) {
			conn.waitForChunksRender();
			ctx.waitFor(mc -> GadaczClient.get().voice() != null && GadaczClient.get().voice().net() != null);

			ctx.runOnClient(mc -> mc.player.connection.sendCommand("gadacz grupa stworz ekipa tajne"));
			ctx.waitTicks(5);
			String group = ctx.computeOnClient(mc -> GadaczClient.get().voice().groupName());
			if (!"ekipa".equals(group)) throw new AssertionError("grupa nie utworzona: " + group);

			ctx.runOnClient(mc -> mc.player.connection.sendCommand("gadacz nieprzeszkadzac"));
			ctx.runOnClient(mc -> mc.player.connection.sendCommand("gadacz"));
			ctx.waitTicks(10);
			ctx.setScreen(() -> new ChatScreen("", false));
			ctx.waitTicks(5);
			ctx.takeScreenshot("gadacz-czat");
			ctx.setScreen(() -> null);

			// Push-to-talk: przytrzymanie V ustawia chęć nadawania (mikrofonu w CI brak, więc tylko flaga)
			ctx.getInput().holdKey(com.mojang.blaze3d.platform.InputConstants.KEY_V);
			ctx.waitTicks(3);
			boolean want = ctx.computeOnClient(mc -> GadaczClient.get().voice().audio().transmitWanted);
			ctx.getInput().releaseKey(com.mojang.blaze3d.platform.InputConstants.KEY_V);
			if (!want) throw new AssertionError("V nie włącza nadawania");

			ctx.takeScreenshot("gadacz-hud");
			ctx.setScreen(() -> new SettingsScreen(null));
			ctx.waitTicks(5);
			ctx.takeScreenshot("gadacz-menu");
			ctx.clickScreenButton("Gracze…");
			ctx.waitForScreen(PlayersScreen.class);
			ctx.takeScreenshot("gadacz-gracze");
			ctx.setScreen(() -> null);

			ctx.runOnClient(mc -> mc.player.connection.sendCommand("gadacz grupa wyjdz"));
			ctx.waitTicks(5);
			if (ctx.computeOnClient(mc -> GadaczClient.get().voice().groupName()) != null) throw new AssertionError("nie wyszedł z grupy");
			if (!ctx.computeOnClient(mc -> GadaczClient.get().config().doNotDisturb)) throw new AssertionError("DND nie włączone");
		}
		try {
			Files.writeString(Path.of("gadacz-gametest-ok.txt"), "OK");
		} catch (Exception ignored) {
		}
	}
}
