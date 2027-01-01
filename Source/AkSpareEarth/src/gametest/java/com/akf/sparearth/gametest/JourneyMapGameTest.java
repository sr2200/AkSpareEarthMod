package com.akf.sparearth.gametest;

import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.world.ResourceDimension;
import journeymap.common.properties.DimensionProperties;
import journeymap.common.properties.PropertiesManager;
import journeymap.common.properties.ServerOption;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;

import java.util.Map;

import static com.akf.sparearth.gametest.TestSupport.*;

/**
 * JourneyMap のサーバー側の設定（詳細設計 7.10）。有効に戻した地図が、開き直し・reload で無効に戻るか。詳細設計 D43・D44。
 * JourneyMap の版を上げたときも、内部のクラスが変わっていないかをここで見る。
 */
public class JourneyMapGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext ctx) {
		listenMessages(ctx);
		TestWorldSave save;
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			save = sp.getWorldSave();
			sp.getConnection().waitForChunksRender();
			writeConfig(sp.getServer(), Map.of());
			ctx.waitTicks(40);
			expect(sp.getServer(), ServerOption.NONE, "after starting");
			enableMapping(sp.getServer());
		}
		// ---- D43：有効に戻しても、開き直すと無効に戻る ----
		try (TestSingleplayerContext sp = save.open()) {
			sp.getConnection().waitForChunksRender();
			ctx.waitTicks(40);
			expect(sp.getServer(), ServerOption.NONE, "after reopening");
			writeConfig(sp.getServer(), Map.of("disableJourneyMap", false));
			enableMapping(sp.getServer());
		}
		// ---- D43：disableJourneyMap = false なら有効のまま ----
		try (TestSingleplayerContext sp = save.open()) {
			sp.getConnection().waitForChunksRender();
			ctx.waitTicks(40);
			check(!ConfigManager.get().disableJourneyMap, "disableJourneyMap should be false");
			expect(sp.getServer(), ServerOption.ALL, "with disableJourneyMap = false");
			// ---- D44：true に変えて reload すると、その場で無効になる ----
			writeConfig(sp.getServer(), Map.of("disableJourneyMap", true));
			ctx.waitTicks(10);
			expect(sp.getServer(), ServerOption.NONE, "after reload");
		}
	}

	private static void enableMapping(TestServerContext server) {
		server.runOnServer(s -> {
			for (ResourceDimension d : ResourceDimension.values()) {
				DimensionProperties p = PropertiesManager.getInstance().getDimProperties(d.key());
				p.surfaceMapping.set(ServerOption.ALL);
				p.minimapEnabled.set(true);
				p.save();
			}
		});
	}

	private static void expect(TestServerContext server, ServerOption option, String when) {
		server.runOnServer(s -> {
			for (ResourceDimension d : ResourceDimension.values()) {
				DimensionProperties p = PropertiesManager.getInstance().getDimProperties(d.key());
				check(p.surfaceMapping.get() == option && p.minimapEnabled.get() == (option != ServerOption.NONE),
						"JourneyMap in " + d + " " + when + ": " + p.surfaceMapping.get() + " " + p.minimapEnabled.get());
			}
		});
	}
}
