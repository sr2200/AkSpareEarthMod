package com.akf.sparearth.gametest;

import com.akf.sparearth.data.WorldStatus;
import com.akf.sparearth.world.ResourceDimension;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static com.akf.sparearth.gametest.TestSupport.*;

/**
 * 保存データを書きかえて開き直すテスト（強制終了・前の版の state.dat・データパックの地形）。
 * 基本設計 T8、詳細設計 D66・D68・D72。
 */
public class RecoveryGameTest implements FabricClientGameTest {
	/** 入場する前に立たせる場所（スーパーフラットの地表）。 */
	private static final Vec3 ENTRY = new Vec3(8.5, -60, 8.5);
	/** データパックの地形タイプ（標準と見分けられるように、地形は LARGE_BIOMES）。 */
	private static final String PRESET = "aktest:custom";

	@Override
	public void runTest(ClientGameTestContext ctx) {
		listenMessages(ctx);
		try {
			crash(ctx, ResourceDimension.OVERWORLD, "資源ワールド 第 1 世代");
			crash(ctx, ResourceDimension.NETHER, "資源ネザー 第 1 世代");
			oldState(ctx);
			dataPackPreset(ctx);
		} catch (IOException e) {
			throw new AssertionError("Could not edit the save", e);
		}
	}

	/**
	 * T8・D68：中にいる状態で強制終了する。プロセスは止めず、中にいる時に保存したファイルの写しを取っておき、
	 * 閉じたあとにワールドをその写しに戻す（落ちた直後のディスクと同じ。閉じる時の転送は写しに入らない）。
	 */
	private static void crash(ClientGameTestContext ctx, ResourceDimension dimension, String name) throws IOException {
		TestWorldSave save;
		Path copy = Files.createTempDirectory("ak_spare_earth_crash");
		try {
			try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
				save = sp.getWorldSave();
				TestServerContext server = sp.getServer();
				sp.getConnection().waitForChunksRender();
				server.runCommand("gamemode creative " + PLAYER);
				writeConfig(server, allManual());
				teleport(server, Level.OVERWORLD, ENTRY.x, ENTRY.y, ENTRY.z);
				enterDimension(ctx, server, dimension);
				server.runOnServer(s -> s.saveEverything(true, true, true));
				ctx.waitTicks(60);  // 書き込みは別のスレッド
				copyTree(save.getSaveDirectory(), copy);
			}
			deleteTree(save.getSaveDirectory());
			copyTree(copy, save.getSaveDirectory());
		} finally {
			deleteTree(copy);
		}
		clearMessages();
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			check(server.computeOnServer(s -> player(s).level().dimension() == Level.OVERWORLD),
					"should be in the overworld after a crash: " + dimension);
			checkNear(position(server), ENTRY, 0.1, "position after a crash in " + dimension);
			waitForMessage(ctx, name + "でログアウトしたため、入場した場所に戻りました", 100);
			check(server.computeOnServer(s -> manager(s, dimension).state().status == WorldStatus.ACTIVE
					&& manager(s, dimension).state().generation == 1), "the generation should stay after a crash");
		}
	}

	/** D66：前の版（資源ネザー・名前・地形タイプなどの前）の形の state.dat でも、世代とシード値が変わらない。 */
	private static void oldState(ClientGameTestContext ctx) throws IOException {
		TestWorldSave save;
		long seed;
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			writeConfig(server, allManual());
			enterDimension(ctx, server, ResourceDimension.OVERWORLD);
			seed = server.computeOnServer(s -> state(s).seed);
			playerCommand(ctx, "akspareearth leave");
			waitOutside(server, 200);
		}
		Path data = save.getSaveDirectory().resolve("data/ak_spare_earth");
		Files.deleteIfExists(data.resolve("nether_state.dat"));
		Files.deleteIfExists(data.resolve("end_state.dat"));
		CompoundTag root = NbtIo.readCompressed(data.resolve("state.dat"), NbtAccounter.unlimitedHeap());
		CompoundTag state = root.getCompound("data").orElseThrow();
		check(state.contains("terrainPreset"), "the new state.dat should have terrainPreset: " + state);
		for (String key : List.of("customName", "terrainPreset", "expireAt", "stays", "theme", "countFrom")) {
			state.remove(key);
		}
		NbtIo.writeCompressed(root, data.resolve("state.dat"));

		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			server.runOnServer(s -> {
				check(state(s).generation == 1 && state(s).seed == seed && state(s).status == WorldStatus.ACTIVE,
						"the generation should stay: " + state(s).generation + " " + state(s).seed + " " + state(s).status);
				check(manager(s, ResourceDimension.NETHER).state().generation == 0, "the nether should start from nothing");
			});
			enterDimension(ctx, server, ResourceDimension.OVERWORLD);
			server.runOnServer(s -> check(state(s).generation == 1
					&& manager(s, ResourceDimension.OVERWORLD).level().getSeed() == seed, "should enter the same generation"));
			checkNoise(server, NoiseGeneratorSettings.OVERWORLD);
		}
	}

	/** D72：データパックの地形タイプで作り、データパックを外して開き直すと標準の地形になる。 */
	private static void dataPackPreset(ClientGameTestContext ctx) throws IOException {
		TestWorldSave save;
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			save = sp.getWorldSave();
			sp.getConnection().waitForChunksRender();
		}
		Path pack = save.getSaveDirectory().resolve("datapacks/aktest");
		Path preset = pack.resolve("data/aktest/worldgen/world_preset/custom.json");
		Files.createDirectories(preset.getParent());
		Files.writeString(pack.resolve("pack.mcmeta"),
				"{\"pack\":{\"description\":\"test\",\"min_format\":[129,0],\"max_format\":[129,0]}}");
		Files.writeString(preset, """
				{"dimensions":{"minecraft:overworld":{"type":"minecraft:overworld","generator":{"type":"minecraft:noise",
				"biome_source":{"type":"minecraft:multi_noise","preset":"minecraft:overworld"},"settings":"minecraft:large_biomes"}}}}""");

		Map<String, Object> config = Map.of("deletionTiming", "MANUAL", "terrainPreset", PRESET);
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			writeConfig(server, config);
			enterDimension(ctx, server, ResourceDimension.OVERWORLD);
			check(server.computeOnServer(s -> PRESET.equals(state(s).terrainPreset)), "should use the preset of the data pack");
			checkNoise(server, NoiseGeneratorSettings.LARGE_BIOMES);
			playerCommand(ctx, "akspareearth leave");
			waitOutside(server, 200);
		}
		deleteTree(pack);
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			enterDimension(ctx, server, ResourceDimension.OVERWORLD);
			check(server.computeOnServer(s -> state(s).generation) == 1, "the generation should stay without the data pack");
			checkNoise(server, NoiseGeneratorSettings.OVERWORLD);
		}
	}

	private static void checkNoise(TestServerContext server, net.minecraft.resources.ResourceKey<NoiseGeneratorSettings> noise) {
		server.runOnServer(s -> {
			ChunkGenerator generator = manager(s, ResourceDimension.OVERWORLD).level().getChunkSource().getGenerator();
			check(generator instanceof NoiseBasedChunkGenerator g && g.generatorSettings().is(noise),
					"the generator should use " + noise.identifier());
		});
	}

	/** ワールドのフォルダを写す。開いている間は読めない session.lock は写さない。 */
	private static void copyTree(Path from, Path to) throws IOException {
		try (Stream<Path> files = Files.walk(from)) {
			for (Path file : files.toList()) {
				Path target = to.resolve(from.relativize(file).toString());
				if (Files.isDirectory(file)) {
					Files.createDirectories(target);
				} else if (!file.getFileName().toString().equals("session.lock")) {
					Files.copy(file, target);
				}
			}
		}
	}

	private static void deleteTree(Path folder) throws IOException {
		try (Stream<Path> files = Files.walk(folder)) {
			for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
				Files.delete(file);
			}
		}
	}


}
