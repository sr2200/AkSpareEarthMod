package com.akf.sparearth.portal;

import com.akf.sparearth.mixin.PortalShapeAccessor;
import com.akf.sparearth.world.ResourceDimension;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.PortalShape;
import org.jspecify.annotations.Nullable;

/**
 * 入場用ポータルの枠の判定（詳細設計 12.1）。サーバーとクライアントの両方で使う。
 * 上辺・下辺がすべてネザライトブロックで、左辺・右辺がすべてダイヤブロックなら資源ワールド行き、
 * すべて古代の残骸なら資源ネザー行き、すべて紫珀ブロックなら資源エンド行き。四隅は見ない。
 */
public final class PortalFrame {
	/** 上辺・下辺の素材（どちらの入場用ポータルも同じ）。 */
	public static final Block TOP_BOTTOM = Blocks.NETHERITE_BLOCK;
	/** 資源ワールド行きの左辺・右辺。 */
	public static final Block SIDE_OVERWORLD = Blocks.DIAMOND_BLOCK;
	/** 資源ネザー行きの左辺・右辺。 */
	public static final Block SIDE_NETHER = Blocks.ANCIENT_DEBRIS;
	/** 資源エンド行きの左辺・右辺。 */
	public static final Block SIDE_END = Blocks.PURPUR_BLOCK;

	/** 枠の種類。 */
	public enum Kind {
		/** 本 Mod の素材を使っていない。普通のネザーポータル */
		VANILLA(null),
		/** 資源ワールドの入場用ポータル（左右がダイヤブロック） */
		SPARE(ResourceDimension.OVERWORLD),
		/** 資源ネザーの入場用ポータル（左右が古代の残骸） */
		SPARE_NETHER(ResourceDimension.NETHER),
		/** 資源エンドの入場用ポータル（左右が紫珀ブロック）。エンドでだけ作れる */
		SPARE_END(ResourceDimension.END),
		/** 本 Mod の素材と他の素材が混ざっている、または配置が違う */
		MIXED(null);

		private final @Nullable ResourceDimension target;

		Kind(@Nullable ResourceDimension target) {
			this.target = target;
		}

		/** 本 Mod の入場用ポータル（資源ワールド行き・資源ネザー行き・資源エンド行き）か。 */
		public boolean isSpare() {
			return target != null;
		}

		/** 行き先の次元。本 Mod の入場用ポータルでなければ null。 */
		public @Nullable ResourceDimension target() {
			return target;
		}
	}

	private PortalFrame() {
	}

	private static boolean isSpareMaterial(BlockState state) {
		return state.is(TOP_BOTTOM) || state.is(SIDE_OVERWORLD) || state.is(SIDE_NETHER) || state.is(SIDE_END);
	}

	/** その次元へ行く入場用ポータル（帰還用ポータルも同じ）の左辺・右辺の素材。 */
	public static Block sideFor(ResourceDimension dimension) {
		return switch (dimension) {
			case OVERWORLD -> SIDE_OVERWORLD;
			case NETHER -> SIDE_NETHER;
			case END -> SIDE_END;
		};
	}

	/** 形から枠の種類を調べる。 */
	public static Kind classify(BlockGetter level, PortalShape shape) {
		PortalShapeAccessor s = (PortalShapeAccessor) shape;
		BlockPos bottomLeft = s.akse$bottomLeft();
		Direction right = s.akse$rightDir();
		int width = s.akse$width();
		int height = s.akse$height();
		if (bottomLeft == null || width <= 0 || height <= 0) {
			return Kind.VANILLA;
		}

		boolean topBottom = true;   // 上辺・下辺がすべてネザライトブロックか
		boolean sidesOverworld = true;  // 左辺・右辺がすべてダイヤブロックか
		boolean sidesNether = true;     // 左辺・右辺がすべて古代の残骸か
		boolean sidesEnd = true;        // 左辺・右辺がすべて紫珀ブロックか
		boolean anySpare = false;   // 本 Mod の素材を 1 つでも使っているか

		BlockPos bottomRow = bottomLeft.below();
		BlockPos topRow = bottomLeft.above(height);
		for (int i = 0; i < width; i++) {
			BlockState bottom = level.getBlockState(bottomRow.relative(right, i));
			BlockState top = level.getBlockState(topRow.relative(right, i));
			topBottom &= bottom.is(TOP_BOTTOM) && top.is(TOP_BOTTOM);
			anySpare |= isSpareMaterial(bottom) || isSpareMaterial(top);
		}
		BlockPos leftColumn = bottomLeft.relative(right.getOpposite());
		BlockPos rightColumn = bottomLeft.relative(right, width);
		for (int j = 0; j < height; j++) {
			BlockState left = level.getBlockState(leftColumn.above(j));
			BlockState rightSide = level.getBlockState(rightColumn.above(j));
			sidesOverworld &= left.is(SIDE_OVERWORLD) && rightSide.is(SIDE_OVERWORLD);
			sidesNether &= left.is(SIDE_NETHER) && rightSide.is(SIDE_NETHER);
			sidesEnd &= left.is(SIDE_END) && rightSide.is(SIDE_END);
			anySpare |= isSpareMaterial(left) || isSpareMaterial(rightSide);
		}

		if (topBottom && sidesOverworld) {
			return Kind.SPARE;
		}
		if (topBottom && sidesNether) {
			return Kind.SPARE_NETHER;
		}
		if (topBottom && sidesEnd) {
			return Kind.SPARE_END;
		}
		return anySpare ? Kind.MIXED : Kind.VANILLA;
	}

	/** ポータルブロックの位置から枠の種類を調べる。ポータルブロックでなければ VANILLA。 */
	public static Kind classifyAt(BlockGetter level, BlockPos portalPos) {
		BlockState state = level.getBlockState(portalPos);
		if (!state.is(Blocks.NETHER_PORTAL)) {
			return Kind.VANILLA;
		}
		PortalShape shape = PortalShape.findAnyShape(level, portalPos, state.getValue(NetherPortalBlock.AXIS));
		return classify(level, shape);
	}
}
