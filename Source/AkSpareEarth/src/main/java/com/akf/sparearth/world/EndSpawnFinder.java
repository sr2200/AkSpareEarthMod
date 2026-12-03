package com.akf.sparearth.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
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
		ChunkPos chunk = new ChunkPos(center.getX() >> 4, center.getZ() >> 4);
		int chunkRadius = (radius >> 4) + 1;
		return level.getChunkSource()
				.addTicketAndLoadWithRadius(TicketType.SPAWN_SEARCH, chunk, chunkRadius)
				.thenApplyAsync(ignored -> scan(level, center, radius), level.getServer());
	}

	private static @Nullable Vec3 scan(ServerLevel level, BlockPos center, int radius) {
		List<int[]> offsets = new ArrayList<>();
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				if (dx * dx + dz * dz <= radius * radius) {
					offsets.add(new int[]{dx, dz});
				}
			}
		}
		offsets.sort(Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1]));  // 中心に近い順

		WorldBorder border = level.getWorldBorder();
		int maxY = level.getMaxY() - NetherSpawnFinder.portalHeight() - 1;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int[] o : offsets) {
			int x = center.getX() + o[0];
			int z = center.getZ() + o[1];
			if (!NetherSpawnFinder.insideBorder(border, x, z)) {
				continue;
			}
			// 一番上のブロックの 1 つ上（奈落の列はワールドの一番下になる）
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			if (y < MIN_Y || y > maxY) {
				continue;
			}
			pos.set(x, y, z);
			if (NetherSpawnFinder.fits(level, pos)) {
				return Vec3.atBottomCenterOf(pos);
			}
		}
		return null;
	}
}
