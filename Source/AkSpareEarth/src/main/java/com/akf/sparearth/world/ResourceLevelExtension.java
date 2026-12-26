package com.akf.sparearth.world;

import net.minecraft.server.level.ServerLevel;

/**
 * ServerLevelMixin で ServerLevel に実装させるインターフェース（詳細設計 4.3・4.4）。
 * 資源ワールドのシード値・テーマと「破棄中」フラグを、ServerLevel のインスタンスごとに持つ。
 */
public interface ResourceLevelExtension {
	/**
	 * WorldFactory.create の間だけ、サーバースレッドで値が入っている。
	 * ServerLevel のコンストラクタの中で、Mixin のフィールド初期化子がこれを読む。
	 */
	ThreadLocal<Long> PENDING_SEED = new ThreadLocal<>();

	/** 資源ワールドなら、そのシード値。それ以外は null。 */
	Long akse$resourceSeed();

	/** 破棄中（チャンク・エンティティ・保存データを保存しない）か。 */
	boolean akse$isDiscarding();

	void akse$setDiscarding(boolean discarding);

	/** 世代のテーマ。資源ワールド以外は平常。チャンクを生成するスレッドからも読む。 */
	WorldTheme akse$theme();

	void akse$setTheme(WorldTheme theme);

	static ResourceLevelExtension of(ServerLevel level) {
		return (ResourceLevelExtension) level;
	}

	/** 破棄中の資源ワールドか。 */
	static boolean isDiscarding(ServerLevel level) {
		return level != null && of(level).akse$isDiscarding();
	}
}
