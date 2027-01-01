package com.akf.sparearth.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.CompletableFuture;

/**
 * 資源エンドの出現位置を探す（詳細設計 6.2.2）。
 * エンドは島が浮いているだけで、ほとんどの場所は奈落になる。バニラの PlayerSpawnFinder は奈落の上を返すことがあるので使わない。
 * <p>
 * 中心のまわりのチャンクを非同期で読み込んでから、サーバースレッドで、列ごとに一番上のブロック（ハイトマップ）を見て、
 * その上に帰還用ポータルを置けるか（NetherSpawnFinder と同じ条件）を確かめる。島の上だけを見るので、列ごとに 1 か所だけ調べる。
 */
public final class EndSpawnFinder {
	/** 島の上とみなす最低の高さ（これより下は奈落）。 */
	private static final int MIN_Y = 1;

	private EndSpawnFinder() {
	}

	/**
	 * center から半径 radius ブロックの中で探す。サーバースレッドから呼ぶ。
	 *
	 * @return 見つかった足元の位置。見つからなければ null
	 */
	public static CompletableFuture<@Nullable Vec3> find(ServerLevel level, BlockPos center, int radius) {
		int maxY = level.getMaxY() - NetherSpawnFinder.portalHeight() - 1;
		return NetherSpawnFinder.search(level, center, radius, pos -> {
			// 一番上のブロックの 1 つ上（奈落の列はワールドの一番下になる）
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
			return y >= MIN_Y && y <= maxY && NetherSpawnFinder.fits(level, pos.setY(y));
		});
	}
}
