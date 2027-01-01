package com.akf.sparearth.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 資源ネザーの出現位置を探す（詳細設計 6.2.1）。
 * バニラの PlayerSpawnFinder は天井のある次元では地表を探せない（決まった高さから下を見るだけ）ので、自前で探す。
 * <p>
 * 中心のまわりのチャンクを非同期で読み込んでから、サーバースレッドで、帰還用ポータルを置けるだけの空洞を探す。
 * 足元が固いブロックで、ポータルの範囲（左右・前後・高さ）がすべて空気（液体なし）、その上にも液体が無い場所を選ぶ。
 */
public final class NetherSpawnFinder {
	/** 探す範囲の下限（溶岩の海より上）。海面からの高さ。 */
	private static final int MIN_ABOVE_SEA = 1;
	/** 探す範囲の上限（岩盤の天井より下）。 */
	private static final int MAX_Y = 112;
	/** ワールドボーダーから離す距離。 */
	private static final double BORDER_MARGIN = 16;
	/** 空いている必要がある範囲（左下 = 足元から）。帰還用ポータル（ReturnPortal）が使う範囲と同じ。 */
	private static final int MIN_DX = -2;
	private static final int MAX_DX = 3;
	private static final int MIN_DZ = -1;
	private static final int MAX_DZ = 1;
	private static final int HEIGHT = 5;

	private NetherSpawnFinder() {
	}

	/**
	 * center から半径 radius ブロックの中で探す。サーバースレッドから呼ぶ。
	 *
	 * @return 見つかった足元の位置。見つからなければ null（呼ぶ側で足場を作る）
	 */
	public static CompletableFuture<@Nullable Vec3> find(ServerLevel level, BlockPos center, int radius) {
		int minY = level.getSeaLevel() + MIN_ABOVE_SEA;
		int maxY = Math.min(MAX_Y, level.getMaxY() - HEIGHT - 1);
		int startY = Math.clamp(center.getY(), minY, maxY);
		return search(level, center, radius, pos -> {
			// 中心の高さに近いほうから、上と下を交互に見る
			for (int i = 0; i <= 2 * (maxY - minY) + 1; i++) {
				int y = (i % 2 == 0) ? startY + i / 2 : startY - (i + 1) / 2;
				if (y >= minY && y <= maxY && fits(level, pos.setY(y))) {
					return true;
				}
			}
			return false;
		});
	}

	/** 1 列（x・z）を調べる。置ける所があれば、pos の高さをそこに合わせて true を返す。 */
	interface Column {
		boolean find(BlockPos.MutableBlockPos pos);
	}

	/** まわりのチャンクを非同期で読み込んでから、サーバースレッドで、中心に近い列から順に調べる（EndSpawnFinder も使う）。 */
	static CompletableFuture<@Nullable Vec3> search(ServerLevel level, BlockPos center, int radius, Column column) {
		ChunkPos chunk = new ChunkPos(center.getX() >> 4, center.getZ() >> 4);
		int chunkRadius = (radius >> 4) + 1;
		return level.getChunkSource()
				.addTicketAndLoadWithRadius(TicketType.SPAWN_SEARCH, chunk, chunkRadius)
				.thenApplyAsync(ignored -> scan(level, center, radius, column), level.getServer());
	}

	private static @Nullable Vec3 scan(ServerLevel level, BlockPos center, int radius, Column column) {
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
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int[] o : offsets) {
			pos.set(center.getX() + o[0], center.getY(), center.getZ() + o[1]);
			if (insideBorder(border, pos.getX(), pos.getZ()) && column.find(pos)) {
				return Vec3.atBottomCenterOf(pos);
			}
		}
		return null;
	}

	/** 帰還用ポータルの範囲が、ワールドボーダーから十分に離れているか。 */
	private static boolean insideBorder(WorldBorder border, int x, int z) {
		return x + MIN_DX >= border.getMinX() + BORDER_MARGIN && x + MAX_DX <= border.getMaxX() - BORDER_MARGIN
				&& z + MIN_DZ >= border.getMinZ() + BORDER_MARGIN && z + MAX_DZ <= border.getMaxZ() - BORDER_MARGIN;
	}

	/** 帰還用ポータルの高さ（足元から上に空いている必要がある段数）。 */
	static int portalHeight() {
		return HEIGHT;
	}

	/** feet を左下にして、帰還用ポータルを置けるか（EndSpawnFinder も使う）。 */
	static boolean fits(ServerLevel level, BlockPos feet) {
		// まず足元と、足・頭の位置だけを見る（ほとんどの位置はここで外れる）
		BlockPos below = feet.below();
		BlockState ground = level.getBlockState(below);
		if (!ground.isFaceSturdy(level, below, Direction.UP) || !level.getFluidState(below).isEmpty()) {
			return false;
		}
		if (!isOpen(level, feet) || !isOpen(level, feet.above())) {
			return false;
		}
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int dx = MIN_DX; dx <= MAX_DX; dx++) {
			for (int dz = MIN_DZ; dz <= MAX_DZ; dz++) {
				for (int dy = 0; dy < HEIGHT; dy++) {
					p.set(feet.getX() + dx, feet.getY() + dy, feet.getZ() + dz);
					if (!isOpen(level, p)) {
						return false;
					}
				}
				// 上から溶岩が流れ込まないように
				p.set(feet.getX() + dx, feet.getY() + HEIGHT, feet.getZ() + dz);
				if (!level.getFluidState(p).isEmpty()) {
					return false;
				}
			}
		}
		return true;
	}

	private static boolean isOpen(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).isAir() && level.getFluidState(pos).isEmpty();
	}
}
