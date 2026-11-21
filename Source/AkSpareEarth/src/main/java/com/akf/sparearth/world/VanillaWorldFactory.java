package com.akf.sparearth.world;

import com.akf.sparearth.AKSpareEarth;
import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.mixin.MinecraftServerAccessor;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.storage.DerivedLevelData;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** 自前実装の WorldFactory（詳細設計 4章）。 */
public final class VanillaWorldFactory implements WorldFactory {
	@Override
	public ServerLevel create(MinecraftServer server, ResourceDimension dimension, long seed, boolean fresh) {
		if (!server.isSameThread()) {
			throw new IllegalStateException("WorldFactory.create must be called on the server thread");
		}
		ResourceKey<Level> key = dimension.key();
		MinecraftServerAccessor accessor = (MinecraftServerAccessor) server;
		if (accessor.akse$getLevels().containsKey(key)) {
			throw new IllegalStateException("Level already registered: " + key);
		}

		// 標準のオーバーワールド・ネザー。現世の地形設定（スーパーフラットなど）は使わない
		boolean nether = dimension == ResourceDimension.NETHER;
		RegistryAccess registries = server.registryAccess();
		Holder<DimensionType> type = registries.lookupOrThrow(Registries.DIMENSION_TYPE)
				.getOrThrow(nether ? BuiltinDimensionTypes.NETHER : BuiltinDimensionTypes.OVERWORLD);
		Holder<NoiseGeneratorSettings> noise = registries.lookupOrThrow(Registries.NOISE_SETTINGS)
				.getOrThrow(nether ? NoiseGeneratorSettings.NETHER : NoiseGeneratorSettings.OVERWORLD);
		Holder<MultiNoiseBiomeSourceParameterList> params = registries
				.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
				.getOrThrow(nether ? MultiNoiseBiomeSourceParameterLists.NETHER : MultiNoiseBiomeSourceParameterLists.OVERWORLD);
		LevelStem stem = new LevelStem(type,
				new NoiseBasedChunkGenerator(MultiNoiseBiomeSource.createFromPreset(params), noise));

		// 時間・天候・難易度・ゲームルールは現世と同じ
		DerivedLevelData levelData = new DerivedLevelData(server.getWorldData(), server.getWorldData().overworldData());

		ServerLevel level;
		ResourceLevelExtension.PENDING_SEED.set(seed);
		try {
			level = new ServerLevel(
					server,
					accessor.akse$getExecutor(),
					accessor.akse$getStorageSource(),
					levelData,
					key,
					stem,
					false,                              // isDebug
					BiomeManager.obfuscateSeed(seed),   // バイオームのシード値
					List.of(),                          // スポナー無し（バニラの追加次元と同じ）
					false);                             // tickTime（時間は現世が進める）
		} finally {
			ResourceLevelExtension.PENDING_SEED.remove();
		}

		accessor.akse$getLevels().put(key, level);

		WorldBorder border = level.getWorldBorder();
		border.setAbsoluteMaxSize(server.getAbsoluteMaxWorldSize());
		if (fresh) {
			// 開き直すときは、保存されている直径のまま（ワールドボーダーは次元ごとの SavedData）
			border.setCenter(0, 0);
			border.setSize(ConfigManager.get().settings(dimension).worldBorderDiameter());
		}
		server.getPlayerList().addWorldborderListener(level);

		ServerLevelEvents.LOAD.invoker().onLevelLoad(server, level);
		return level;
	}

	@Override
	public void unload(MinecraftServer server, ServerLevel level) {
		if (!server.isSameThread()) {
			throw new IllegalStateException("WorldFactory.unload must be called on the server thread");
		}
		if (!level.players().isEmpty()) {
			throw new IllegalStateException("Players are still in " + level.dimension());
		}
		// close() の保存も止める（ServerChunkCacheMixin・ServerLevelMixin）
		ResourceLevelExtension.of(level).akse$setDiscarding(true);
		level.noSave = true;

		ServerLevelEvents.UNLOAD.invoker().onLevelUnload(server, level);
		((MinecraftServerAccessor) server).akse$getLevels().remove(level.dimension());
		try {
			level.close();
		} catch (IOException e) {
			AKSpareEarth.LOGGER.error("Failed to close {}", level.dimension(), e);
		}
	}

	@Override
	public Path directoryOf(MinecraftServer server, ResourceKey<Level> key) {
		return ((MinecraftServerAccessor) server).akse$getStorageSource().getDimensionPath(key);
	}
}
