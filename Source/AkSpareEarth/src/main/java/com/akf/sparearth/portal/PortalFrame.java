package com.akf.sparearth.portal;

import com.akf.sparearth.mixin.PortalShapeAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.PortalShape;

/**
 * 入場用ポータルの枠の判定（詳細設計 12.1）。サーバーとクライアントの両方で使う。
 * 上辺・下辺がすべてネザライトブロック、左辺・右辺がすべてダイヤブロックなら本 Mod のポータル。四隅は見ない。
 */
public final class PortalFrame {
	/** 枠の種類。 */
	public enum Kind {
		/** 本 Mod の素材（ネザライトブロック・ダイヤブロック）を使っていない。普通のネザーポータル */
		VANILLA,
		/** 本 Mod の入場用ポータル */
		SPARE,
		/** 本 Mod の素材と他の素材が混ざっている、または配置が違う */
		MIXED
	}

	private PortalFrame() {
	}

	private static boolean isSpareMaterial(BlockState state) {
		return state.is(Blocks.NETHERITE_BLOCK) || state.is(Blocks.DIAMOND_BLOCK);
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

		boolean pattern = true;   // 本 Mod の配置どおりか
		boolean anySpare = false; // 本 Mod の素材を 1 つでも使っているか

		// 上辺・下辺：ネザライトブロック
		BlockPos bottomRow = bottomLeft.below();
		BlockPos topRow = bottomLeft.above(height);
		for (int i = 0; i < width; i++) {
			BlockState bottom = level.getBlockState(bottomRow.relative(right, i));
			BlockState top = level.getBlockState(topRow.relative(right, i));
			pattern &= bottom.is(Blocks.NETHERITE_BLOCK) && top.is(Blocks.NETHERITE_BLOCK);
			anySpare |= isSpareMaterial(bottom) || isSpareMaterial(top);
		}
		// 左辺・右辺：ダイヤブロック
		BlockPos leftColumn = bottomLeft.relative(right.getOpposite());
		BlockPos rightColumn = bottomLeft.relative(right, width);
		for (int j = 0; j < height; j++) {
			BlockState left = level.getBlockState(leftColumn.above(j));
			BlockState rightSide = level.getBlockState(rightColumn.above(j));
			pattern &= left.is(Blocks.DIAMOND_BLOCK) && rightSide.is(Blocks.DIAMOND_BLOCK);
			anySpare |= isSpareMaterial(left) || isSpareMaterial(rightSide);
		}

		if (pattern) {
			return Kind.SPARE;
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

	public static boolean isSpare(BlockGetter level, BlockPos portalPos) {
		return classifyAt(level, portalPos) == Kind.SPARE;
	}
}
