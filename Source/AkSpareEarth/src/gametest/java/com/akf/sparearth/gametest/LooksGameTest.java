package com.akf.sparearth.gametest;

import com.akf.sparearth.client.config.SpareEarthConfigScreen;
import com.akf.sparearth.client.portal.SparePortalClient;
import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.config.SpareEarthConfig;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.Map;

import static com.akf.sparearth.gametest.TestSupport.*;

/**
 * 見た目の画像を build/run/clientGameTest/screenshots に撮る（判定は人か Claude が画像を見て行う）。
 * 基本設計 T37・T46（色）・T93（設定画面）、詳細設計 D56・D57、長い名前のボスバー。
 */
public class LooksGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext ctx) {
		listenMessages(ctx);
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			server.runCommand("gamemode creative " + PLAYER);
			server.runCommand("time set noon");
			writeConfig(server, Map.of("deletionTiming", "MANUAL"));

			// 左から：資源ワールド（チャンクの端 x=0 をまたぐ）・資源ネザー・普通のネザーポータル・資源エンド（エンドでしか作れないので直接置く）
			lightFrame(server, Level.OVERWORLD, new BlockPos(-1, -59, 8), 2, 3, "netherite_block", "diamond_block");
			lightFrame(server, Level.OVERWORLD, new BlockPos(4, -59, 8), 2, 3, "netherite_block", "ancient_debris");
			lightFrame(server, Level.OVERWORLD, new BlockPos(9, -59, 8), 2, 3, "obsidian", "obsidian");
			BlockPos end = new BlockPos(14, -59, 8);
			lightFrame(server, Level.OVERWORLD, end, 2, 3, "netherite_block", "purpur_block");
			server.runOnServer(s -> {
				for (BlockPos p : BlockPos.betweenClosed(end, end.offset(1, 2, 0))) {
					s.overworld().setBlock(p, net.minecraft.world.level.block.Blocks.NETHER_PORTAL.defaultBlockState(), 2 | 16);
				}
			});
			server.runCommand("tp " + PLAYER + " 8 -59 17 180 5");
			ctx.waitTicks(60);
			shoot(ctx, "portals");

			ctx.runOnClient(mc -> {
				SpareEarthConfig config = ConfigManager.get().copy();
				config.portalColor = "#FF00FF";
				ConfigManager.saveAndApply(config);
				SparePortalClient.redraw();
			});
			ctx.waitTicks(60);
			shoot(ctx, "portals_recolored");

			// ---- 長い名前のボスバー ----
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "worldName", "長い名前の採掘場".repeat(8)));
			playerCommand(ctx, "akspareearth enter");
			waitInResource(server);
			sp.getConnection().waitForChunksRender();
			ctx.waitTicks(40);
			shoot(ctx, "bossbar_long_name");

			// ---- 設定画面（日本語・英語） ----
			writeConfig(server, Map.of("deletionTiming", "MANUAL"));
			for (String language : new String[]{"ja_jp", "en_us"}) {
				useLanguage(ctx, language);
				ctx.setScreen(() -> SpareEarthConfigScreen.create(null));
				ctx.waitTicks(10);
				for (int tab = 0; tab < 6; tab++) {
					int index = tab;
					ctx.runOnClient(mc -> tabs(mc.gui.screen()).selectTab(index, false));
					ctx.waitTicks(5);
					shoot(ctx, "config_" + language + "_" + tab);
				}
				ctx.setScreen(() -> null);
			}
		} finally {
			useLanguage(ctx, "ja_jp");
		}
	}

	private static void shoot(ClientGameTestContext ctx, String name) {
		ctx.takeScreenshot(name);
	}

	private static TabNavigationBar tabs(Screen screen) {
		return screen.children().stream().filter(c -> c instanceof TabNavigationBar).map(c -> (TabNavigationBar) c)
				.findFirst().orElseThrow(() -> new AssertionError("The config screen has no tabs"));
	}
}
