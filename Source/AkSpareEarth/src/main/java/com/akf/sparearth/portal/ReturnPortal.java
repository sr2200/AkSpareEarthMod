package com.akf.sparearth.portal;

import com.akf.sparearth.world.ResourceDimension;
import com.akf.sparearth.world.ResourceWorldManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.PortalShape;

/**
 * 資源ワールド側の帰還用ポータル（詳細設計 12.1）。
 * ネザーポータルと同じく、出現位置に自動で作る。プレイヤーはポータルの中に出る。
 * 壊せないようにする（壊してネザライトブロック・ダイヤブロック・古代の残骸を稼げないようにするため）。
 * 資源ネザーでは左辺・右辺が古代の残骸、資源エンドでは紫珀ブロックになる（入場用ポータルと同じ素材）。
 * <p>
 * 形は最小の大きさ（内側 2×3）で、向きは X 軸。左下 = 出現位置（足元のブロック）。
 * <pre>
 *  O N N O     N = ネザライトブロック、D = ダイヤブロック、O = 黒曜石（四隅）、# = ポータル
 *  D # # D
 *  D # # D
 *  D @ # D     @ = 出現位置（左下）
 *  O N N O
 * </pre>
 */
public final class ReturnPortal {
	private static final int WIDTH = 2;
	private static final int HEIGHT = 3;
	private static final Direction RIGHT = Direction.EAST;
	private static final int UPDATE_FLAGS = 2 | 16;  // クライアントに送る・隣に形の更新を伝えない（バニラのポータル生成と同じ）

	private ReturnPortal() {
	}

	/** 出現位置 feet を左下にして帰還用ポータルを作る。左下を返す。 */
	public static BlockPos build(ServerLevel level, BlockPos feet) {
		BlockPos bottomLeft = feet.immutable();

		// 前後と左右にゆとりを空け、足場を置く
		Block footing = footingFor(level);
		for (int dx = -2; dx <= WIDTH + 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				BlockPos floor = bottomLeft.offset(dx, -1, dz);
				BlockState ground = level.getBlockState(floor);
				if (ground.isAir() || !level.getFluidState(floor).isEmpty()) {
					level.setBlock(floor, footing.defaultBlockState(), 3);
				}
				for (int dy = 0; dy <= HEIGHT; dy++) {
					level.setBlock(bottomLeft.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
				}
			}
		}

		// 枠：上辺・下辺がネザライトブロック、左辺・右辺がダイヤブロック（資源ネザーは古代の残骸）、四隅は黒曜石
		ResourceDimension dimension = ResourceDimension.of(level);
		BlockState side = PortalFrame.sideFor(dimension != null ? dimension : ResourceDimension.OVERWORLD).defaultBlockState();
		for (int i = 0; i < WIDTH; i++) {
			level.setBlock(bottomLeft.relative(RIGHT, i).below(), Blocks.NETHERITE_BLOCK.defaultBlockState(), 3);
			level.setBlock(bottomLeft.relative(RIGHT, i).above(HEIGHT), Blocks.NETHERITE_BLOCK.defaultBlockState(), 3);
		}
		BlockPos left = bottomLeft.relative(RIGHT.getOpposite());
		BlockPos right = bottomLeft.relative(RIGHT, WIDTH);
		for (int j = 0; j < HEIGHT; j++) {
			level.setBlock(left.above(j), side, 3);
			level.setBlock(right.above(j), side, 3);
		}
		level.setBlock(left.below(), Blocks.OBSIDIAN.defaultBlockState(), 3);
		level.setBlock(right.below(), Blocks.OBSIDIAN.defaultBlockState(), 3);
		level.setBlock(left.above(HEIGHT), Blocks.OBSIDIAN.defaultBlockState(), 3);
		level.setBlock(right.above(HEIGHT), Blocks.OBSIDIAN.defaultBlockState(), 3);

		// ポータルブロック（バニラの火をつけたときと同じ処理。形が見つからなければ直接置く）
		PortalShape.findEmptyPortalShape(level, bottomLeft, Direction.Axis.X).ifPresentOrElse(
				shape -> shape.createPortalBlocks(level),
				() -> {
					BlockState portal = Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS, Direction.Axis.X);
					for (int i = 0; i < WIDTH; i++) {
						for (int j = 0; j < HEIGHT; j++) {
							level.setBlock(bottomLeft.relative(RIGHT, i).above(j), portal, UPDATE_FLAGS);
						}
					}
				});
		return bottomLeft;
	}

	/** 足場に置くブロック。資源エンドはまわりに合わせてエンドストーン、それ以外は石。 */
	public static Block footingFor(Level level) {
		return ResourceDimension.of(level) == ResourceDimension.END ? Blocks.END_STONE : Blocks.STONE;
	}

	/** 帰還用ポータル（枠・四隅・ポータルブロック）の位置か。資源ワールド・資源ネザーの中だけで true になる。 */
	public static boolean isProtected(Level level, BlockPos pos) {
		ResourceWorldManager manager = ResourceWorldManager.of(level);
		if (manager == null) {
			return false;
		}
		BlockPos bottomLeft = manager.state().returnPortal;
		if (bottomLeft == null || pos.getZ() != bottomLeft.getZ()) {
			return false;
		}
		int dx = pos.getX() - bottomLeft.getX();
		int dy = pos.getY() - bottomLeft.getY();
		return dx >= -1 && dx <= WIDTH && dy >= -1 && dy <= HEIGHT;
	}
}
