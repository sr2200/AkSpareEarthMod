package com.akf.sparearth.gametest;

import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.data.WorldStatus;
import com.akf.sparearth.world.ResourceDimension;
import com.akf.sparearth.world.ResourceWorldManager;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

import java.util.Map;

import static com.akf.sparearth.gametest.TestSupport.*;

/**
 * 資源ワールドの地形タイプ（terrainPreset）。設定は次の世代から効く・使えない ID は標準の地形になる。
 * 基本設計 T82〜T84。
 */
public class TerrainPresetGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext ctx) {
		listenMessages(ctx);
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			server.runCommand("gamemode creative " + PLAYER);

			// ---- T82：アンプリファイドで作る。info に地形タイプが出る ----
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "terrainPreset", "minecraft:amplified"));
			playerCommand(ctx, "akspareearth enter");
			waitInResource(server);
			checkTerrain(server, "minecraft:amplified", NoiseGeneratorSettings.AMPLIFIED);
			clearMessages();
			playerCommand(ctx, "akspareearth info");
			waitForMessage(ctx, "地形タイプ：", 100);

			// ---- T83：設定を変えても今の世代はそのまま。次の世代から変わる。minecraft: は省略できる ----
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "terrainPreset", "large_biomes"));
			check("minecraft:large_biomes".equals(ConfigManager.get().terrainPreset),
					"the ID should get the minecraft: namespace: " + ConfigManager.get().terrainPreset);
			checkTerrain(server, "minecraft:amplified", NoiseGeneratorSettings.AMPLIFIED);
			recreate(ctx, server);
			checkTerrain(server, "minecraft:large_biomes", NoiseGeneratorSettings.LARGE_BIOMES);

			// ---- T84：スーパーフラット・無い ID は、reload で知らせて標準の地形で作る ----
			clearMessages();
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "terrainPreset", "minecraft:flat"));
			// writeConfig の reload はコンソールから。知らせはプレイヤーが reload したときに届く
			playerCommand(ctx, "akspareearth reload");
			waitForMessage(ctx, "は使えないため", 100);
			recreate(ctx, server);
			checkTerrain(server, "minecraft:normal", NoiseGeneratorSettings.OVERWORLD);

			clearMessages();
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "terrainPreset", "example:no_such_preset"));
			// writeConfig の reload はコンソールから。知らせはプレイヤーが reload したときに届く
			playerCommand(ctx, "akspareearth reload");
			waitForMessage(ctx, "は使えないため", 100);
			recreate(ctx, server);
			checkTerrain(server, "minecraft:normal", NoiseGeneratorSettings.OVERWORLD);
		}
	}

	/** 中にいる状態で reset し、削除が終わったら入り直す。 */
	private static void recreate(ClientGameTestContext ctx, TestServerContext server) {
		long generation = server.computeOnServer(s -> state(s).generation);
		server.runCommand("akspareearth reset");
		waitOutside(server, 200);
		server.waitFor(s -> state(s).status == WorldStatus.NONE, 20 * 30);
		playerCommand(ctx, "akspareearth enter");
		waitInResource(server);
		check(server.computeOnServer(s -> state(s).generation) == generation + 1, "should be the next generation");
	}

	private static void checkTerrain(TestServerContext server, String preset, ResourceKey<NoiseGeneratorSettings> noise) {
		server.runOnServer(s -> {
			check(preset.equals(state(s).terrainPreset), "terrainPreset should be " + preset + ": " + state(s).terrainPreset);
			ChunkGenerator generator = level(s).getChunkSource().getGenerator();
			check(generator instanceof NoiseBasedChunkGenerator noiseGen && noiseGen.generatorSettings().is(noise),
					"the generator should use " + noise.identifier() + ": " + generator);
		});
	}

	private static ServerLevel level(MinecraftServer server) {
		return ResourceWorldManager.get(server, ResourceDimension.OVERWORLD).level();
	}
}
