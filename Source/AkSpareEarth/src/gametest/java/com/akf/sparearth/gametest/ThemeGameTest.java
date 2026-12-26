package com.akf.sparearth.gametest;

import com.akf.sparearth.AKSpareEarth;
import com.akf.sparearth.api.ResourceWorldKind;
import com.akf.sparearth.api.SpareEarthApi;
import com.akf.sparearth.data.WorldStatus;
import com.akf.sparearth.world.ResourceDimension;
import com.akf.sparearth.world.ResourceWorldManager;
import com.akf.sparearth.world.RichOres;
import com.akf.sparearth.world.WorldTheme;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

import java.util.List;
import java.util.Map;

import static com.akf.sparearth.gametest.TestSupport.*;

/** 世代のテーマ（基本設計 4.5、T102〜T107）。 */
public class ThemeGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext ctx) {
		listenMessages(ctx);
		TestWorldSave save;
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			server.runCommand("gamemode creative " + PLAYER);

			// ---- T102：険しい山。知らせ・info・API に出て、地形はアンプリファイド ----
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "themeChancePercent", 100, "themes", List.of("rugged")));
			clearMessages();
			playerCommand(ctx, "akspareearth enter");
			waitInResource(server);
			waitForMessage(ctx, "険しい山の世代", 100);
			check(theme(server).equals("rugged"), "theme: " + theme(server));
			check("minecraft:amplified".equals(server.computeOnServer(s -> state(s).terrainPreset)), "the terrain of the theme");
			clearMessages();
			playerCommand(ctx, "akspareearth info");
			waitForMessage(ctx, "テーマ：険しい山の世代", 100);

			// ---- T103：遺跡。試練の間の間隔が 34・12 から 24・8 チャンクになる。現世の配置はそのまま ----
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "themeChancePercent", 100, "themes", List.of("ruins")));
			check(theme(server).equals("rugged"), "the present generation keeps its theme");
			next(ctx, server);
			check(theme(server).equals("ruins"), "theme: " + theme(server));
			check("minecraft:normal".equals(server.computeOnServer(s -> state(s).terrainPreset)), "the terrain of the ruins");
			check(spacing(server, true).equals("24/8"), "trial chambers in the ruins: " + spacing(server, true));
			check(spacing(server, false).equals("34/12"), "trial chambers in the overworld: " + spacing(server, false));
		}

		// ---- T105：開き直しても、テーマと構造物の多さが残る ----
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			check(theme(server).equals("ruins"), "theme after reopening: " + theme(server));
			check(spacing(server, true).equals("24/8"), "trial chambers after reopening: " + spacing(server, true));

			// ---- T104：確率 0 なら平常。知らせは出ない ----
			writeConfig(server, Map.of("deletionTiming", "MANUAL"));
			clearMessages();
			next(ctx, server);
			check(theme(server).equals("normal"), "theme: " + theme(server));
			check(spacing(server, true).equals("34/12"), "trial chambers in an ordinary generation: " + spacing(server, true));
			check(!hasMessage("今回は"), "no notice in an ordinary generation");

			// ---- T106・T107：同じシード値の平常・鉱脈・宝石で、同じ場所の鉱石を数えて比べる ----
			Ores normal = ores(ctx, server, "normal");
			Ores veins = ores(ctx, server, "veins");
			check(hasMessage("鉱脈の世代"), "the notice of the veins");
			Ores gems = ores(ctx, server, "gems");
			check(hasMessage("宝石の世代"), "the notice of the gems");
			String all = "normal " + normal + ", veins " + veins + ", gems " + gems;
			AKSpareEarth.LOGGER.info("Ores: {}", all);
			check(twice(veins.metals, normal.metals) && same(veins.gems, normal.gems), "ores of the veins: " + all);
			check(twice(gems.gems, normal.gems) && same(gems.metals, normal.metals), "ores of the gems: " + all);
		}
	}

	private record Ores(int metals, int gems) {
	}

	/** 空洞に触れて消える分や、重なりがあるので、ちょうど 2 倍にはならない。 */
	private static boolean twice(int count, int normal) {
		return count > normal * 1.6 && count < normal * 2.4;
	}

	/** 増やさない鉱石は、増えた鉱石と重なる分しか変わらない。 */
	private static boolean same(int count, int normal) {
		return Math.abs(count - normal) < normal * 0.1;
	}

	/** 決まったシード値の次の世代を作り、まん中の 7×7 チャンクの鉱石を数える。 */
	private static Ores ores(ClientGameTestContext ctx, TestServerContext server, String theme) {
		writeConfig(server, Map.of("deletionTiming", "MANUAL", "themeChancePercent", theme.equals("normal") ? 0 : 100,
				"themes", theme.equals("normal") ? List.of() : List.of(theme)));
		server.runOnServer(s -> state(s).nextSeed = 20261226L);
		clearMessages();
		next(ctx, server);
		check(theme(server).equals(theme), "theme: " + theme(server));
		return server.computeOnServer(s -> {
			ServerLevel level = resource(s);
			check(level.getSeed() == 20261226L, "the seed of the generation");
			int[] counts = new int[2];
			for (int x = -3; x <= 3; x++) {
				for (int z = -3; z <= 3; z++) {
					for (LevelChunkSection section : level.getChunk(x, z).getSections()) {
						section.getStates().count((block, n) -> {
							if (RichOres.of(WorldTheme.VEINS).stream().anyMatch(block::is)) {
								counts[0] += n;
							} else if (RichOres.of(WorldTheme.GEMS).stream().anyMatch(block::is)) {
								counts[1] += n;
							}
						});
					}
				}
			}
			return new Ores(counts[0], counts[1]);
		});
	}

	private static String theme(TestServerContext server) {
		return server.computeOnServer(s -> SpareEarthApi.info(s, ResourceWorldKind.OVERWORLD).orElseThrow().theme());
	}

	/** 試練の間の「間隔/最小の間」（チャンク）。 */
	private static String spacing(TestServerContext server, boolean resource) {
		return server.computeOnServer(s -> {
			ServerLevel level = resource ? resource(s) : s.overworld();
			var structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(BuiltinStructures.TRIAL_CHAMBERS);
			var state = level == s.overworld()
					? resource(s).getChunkSource().getGenerator().createState(level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET),
							level.getChunkSource().randomState(), 1L)
					: level.getChunkSource().getGeneratorState();
			return state.getPlacementsForStructure(structure).stream().filter(p -> p instanceof RandomSpreadStructurePlacement)
					.map(p -> ((RandomSpreadStructurePlacement) p).spacing() + "/" + ((RandomSpreadStructurePlacement) p).separation())
					.findFirst().orElse("none");
		});
	}

	private static ServerLevel resource(MinecraftServer server) {
		return ResourceWorldManager.get(server, ResourceDimension.OVERWORLD).level();
	}

	private static void next(ClientGameTestContext ctx, TestServerContext server) {
		server.runCommand("akspareearth reset");
		waitOutside(server, 200);
		server.waitFor(s -> state(s).status == WorldStatus.NONE, 20 * 30);
		playerCommand(ctx, "akspareearth enter");
		waitInResource(server);
		ctx.waitTicks(20);
	}
}
