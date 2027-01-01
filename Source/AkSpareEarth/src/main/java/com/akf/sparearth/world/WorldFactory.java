package com.akf.sparearth.world;

import com.akf.sparearth.AKSpareEarth;
import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.mixin.MinecraftServerAccessor;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.DerivedLevelData;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** ディメンションの生成・破棄（詳細設計 4章）。 */
public final class WorldFactory {
	/**
	 * 資源ワールド（または資源ネザー・資源エンド）を作って登録する。
	 * サーバースレッドの、ワールドの tick の外（LevelTaskQueue・SERVER_STARTED）から呼ぶこと。
	 *
	 * @param dimension 作る次元の種類（ディメンション ID とワールドボーダーの設定が決まる）
	 * @param stem      ディメンションタイプと地形生成（TerrainPresets で作る）
	 * @param theme     世代のテーマ（遺跡なら DenseStructures、鉱脈・宝石なら RichOres が働く。地形は stem で決まっている）
	 * @param fresh     true なら新しい世代として作る（ワールドボーダーを設定する）。false なら保存済みの世代を開き直す
	 */
	public ServerLevel create(MinecraftServer server, ResourceDimension dimension, LevelStem stem, long seed,
							  WorldTheme theme, boolean fresh) {
		if (!server.isSameThread()) {
			throw new IllegalStateException("WorldFactory.create must be called on the server thread");
		}
		ResourceKey<Level> key = dimension.key();
		MinecraftServerAccessor accessor = (MinecraftServerAccessor) server;
		if (accessor.akse$getLevels().containsKey(key)) {
			throw new IllegalStateException("Level already registered: " + key);
		}

		// 時間・天候・難易度・ゲームルールは現世と同じ
		DerivedLevelData levelData = new DerivedLevelData(server.getWorldData(), server.getWorldData().overworldData());

		ServerLevel level;
		ResourceLevelExtension.PENDING_SEED.set(seed);
		DenseStructures.PENDING.set(theme == WorldTheme.RUINS);
		try {
			level = new ServerLevel(
					server,
					accessor.akse$getExecutor(),
					accessor.akse$getStorageSource(),
					levelData,
					key,
					stem,
					List.of(),                          // スポナー無し（バニラの追加次元と同じ）
					false);                             // tickTime（時間は現世が進める）
		} finally {
			ResourceLevelExtension.PENDING_SEED.remove();
			DenseStructures.PENDING.remove();
		}

		ResourceLevelExtension.of(level).akse$setTheme(theme);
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

	/** 登録を外してアンロードする（チャンクは保存しない）。呼んでよい場所は create と同じ。 */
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

	/** 保存フォルダの場所を返す。 */
	public Path directoryOf(MinecraftServer server, ResourceKey<Level> key) {
		return ((MinecraftServerAccessor) server).akse$getStorageSource().getDimensionPath(key);
	}
}
