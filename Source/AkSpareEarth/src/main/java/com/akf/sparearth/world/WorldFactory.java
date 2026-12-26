package com.akf.sparearth.world;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.LevelStem;

import java.nio.file.Path;

/** ディメンションの生成・破棄（詳細設計 4.1）。将来ライブラリ版に差し替えられるようにインターフェースにしている。 */
public interface WorldFactory {
	/**
	 * 資源ワールド（または資源ネザー）を作って登録する。
	 * サーバースレッドの、ワールドの tick の外（LevelTaskQueue・SERVER_STARTED）から呼ぶこと。
	 *
	 * @param dimension 作る次元の種類（ディメンション ID とワールドボーダーの設定が決まる）
	 * @param stem      ディメンションタイプと地形生成（TerrainPresets で作る）
	 * @param theme     世代のテーマ（遺跡なら DenseStructures、鉱脈・宝石なら RichOres が働く。地形は stem で決まっている）
	 * @param fresh     true なら新しい世代として作る（ワールドボーダーを設定する）。false なら保存済みの世代を開き直す
	 */
	ServerLevel create(MinecraftServer server, ResourceDimension dimension, LevelStem stem, long seed, WorldTheme theme,
					   boolean fresh);

	/** 登録を外してアンロードする（チャンクは保存しない）。呼んでよい場所は create と同じ。 */
	void unload(MinecraftServer server, ServerLevel level);

	/** 保存フォルダの場所を返す。 */
	Path directoryOf(MinecraftServer server, ResourceKey<Level> key);
}
