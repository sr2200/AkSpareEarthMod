package com.akf.sparearth.portal;

import com.akf.sparearth.TestBootstrap;
import com.akf.sparearth.world.ResourceDimension;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.portal.PortalShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 入場用ポータルの枠の判定（詳細設計 12.1）。 */
class PortalFrameTest {
	/** ポータルの内側の左下。 */
	private static final BlockPos BOTTOM_LEFT = new BlockPos(0, 64, 0);
	private static final int WIDTH = 2;
	private static final int HEIGHT = 3;

	@BeforeAll
	static void bootstrap() {
		TestBootstrap.init();
	}

	/** ブロックを置いた場所だけを覚える、テスト用の BlockGetter。 */
	private static final class FakeLevel implements BlockGetter {
		final Map<BlockPos, BlockState> blocks = new HashMap<>();

		void set(BlockPos pos, Block block) {
			blocks.put(pos.immutable(), block.defaultBlockState());
		}

		@Override
		public BlockEntity getBlockEntity(BlockPos pos) {
			return null;
		}

		@Override
		public BlockState getBlockState(BlockPos pos) {
			return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
		}

		@Override
		public FluidState getFluidState(BlockPos pos) {
			return getBlockState(pos).getFluidState();
		}

		@Override
		public int getHeight() {
			return 384;
		}

		@Override
		public int getMinY() {
			return -64;
		}
	}

	/** X 軸向きの枠（幅 2・高さ 3）を作る。四隅は corner、上辺・下辺は topBottom、左辺・右辺は side。 */
	private static FakeLevel frame(Block topBottom, Block side, Block corner) {
		FakeLevel level = new FakeLevel();
		Direction right = Direction.EAST;
		for (int i = -1; i <= WIDTH; i++) {
			boolean isCorner = i == -1 || i == WIDTH;
			level.set(BOTTOM_LEFT.relative(right, i).below(), isCorner ? corner : topBottom);
			level.set(BOTTOM_LEFT.relative(right, i).above(HEIGHT), isCorner ? corner : topBottom);
		}
		for (int j = 0; j < HEIGHT; j++) {
			level.set(BOTTOM_LEFT.relative(right, -1).above(j), side);
			level.set(BOTTOM_LEFT.relative(right, WIDTH).above(j), side);
			for (int i = 0; i < WIDTH; i++) {
				level.blocks.put(BOTTOM_LEFT.relative(right, i).above(j),
						Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS, Direction.Axis.X));
			}
		}
		return level;
	}

	private static PortalShape shape() throws ReflectiveOperationException {
		Constructor<PortalShape> c = PortalShape.class.getDeclaredConstructor(Direction.Axis.class, int.class, Direction.class,
				BlockPos.class, int.class, int.class);
		c.setAccessible(true);
		return c.newInstance(Direction.Axis.X, WIDTH * HEIGHT, Direction.EAST, BOTTOM_LEFT, WIDTH, HEIGHT);
	}

	private static PortalFrame.Kind classify(FakeLevel level) throws ReflectiveOperationException {
		return PortalFrame.classify(level, shape());
	}

	@Test
	void spareFrames() throws Exception {
		assertEquals(PortalFrame.Kind.SPARE, classify(frame(Blocks.NETHERITE_BLOCK, Blocks.DIAMOND_BLOCK, Blocks.OBSIDIAN)));
		assertEquals(PortalFrame.Kind.SPARE_NETHER, classify(frame(Blocks.NETHERITE_BLOCK, Blocks.ANCIENT_DEBRIS, Blocks.OBSIDIAN)));
		assertEquals(PortalFrame.Kind.SPARE_END, classify(frame(Blocks.NETHERITE_BLOCK, Blocks.PURPUR_BLOCK, Blocks.OBSIDIAN)));
	}

	@Test
	void cornersAreIgnored() throws Exception {
		assertEquals(PortalFrame.Kind.SPARE, classify(frame(Blocks.NETHERITE_BLOCK, Blocks.DIAMOND_BLOCK, Blocks.AIR)));
		assertEquals(PortalFrame.Kind.SPARE, classify(frame(Blocks.NETHERITE_BLOCK, Blocks.DIAMOND_BLOCK, Blocks.DIRT)));
	}

	@Test
	void vanillaFrame() throws Exception {
		assertEquals(PortalFrame.Kind.VANILLA, classify(frame(Blocks.OBSIDIAN, Blocks.OBSIDIAN, Blocks.OBSIDIAN)));
		// 四隅だけ本 Mod の素材でも普通のネザーポータル
		assertEquals(PortalFrame.Kind.VANILLA, classify(frame(Blocks.OBSIDIAN, Blocks.OBSIDIAN, Blocks.DIAMOND_BLOCK)));
	}

	@Test
	void mixedFrames() throws Exception {
		// 上下と左右が入れ替わっている
		assertEquals(PortalFrame.Kind.MIXED, classify(frame(Blocks.DIAMOND_BLOCK, Blocks.NETHERITE_BLOCK, Blocks.OBSIDIAN)));
		// 上下だけネザライト
		assertEquals(PortalFrame.Kind.MIXED, classify(frame(Blocks.NETHERITE_BLOCK, Blocks.OBSIDIAN, Blocks.OBSIDIAN)));
		// 左右だけダイヤ
		assertEquals(PortalFrame.Kind.MIXED, classify(frame(Blocks.OBSIDIAN, Blocks.DIAMOND_BLOCK, Blocks.OBSIDIAN)));

		// 左辺のうち 1 つだけ黒曜石
		FakeLevel oneOff = frame(Blocks.NETHERITE_BLOCK, Blocks.DIAMOND_BLOCK, Blocks.OBSIDIAN);
		oneOff.set(BOTTOM_LEFT.west().above(1), Blocks.OBSIDIAN);
		assertEquals(PortalFrame.Kind.MIXED, classify(oneOff));

		// 左右でダイヤと古代の残骸が混ざっている
		FakeLevel twoSides = frame(Blocks.NETHERITE_BLOCK, Blocks.DIAMOND_BLOCK, Blocks.OBSIDIAN);
		for (int j = 0; j < HEIGHT; j++) {
			twoSides.set(BOTTOM_LEFT.east(WIDTH).above(j), Blocks.ANCIENT_DEBRIS);
		}
		assertEquals(PortalFrame.Kind.MIXED, classify(twoSides));

		// 上辺のうち 1 つだけ黒曜石
		FakeLevel topOff = frame(Blocks.NETHERITE_BLOCK, Blocks.PURPUR_BLOCK, Blocks.OBSIDIAN);
		topOff.set(BOTTOM_LEFT.above(HEIGHT), Blocks.OBSIDIAN);
		assertEquals(PortalFrame.Kind.MIXED, classify(topOff));
	}

	@Test
	void classifyAtNonPortalIsVanilla() {
		FakeLevel level = frame(Blocks.NETHERITE_BLOCK, Blocks.DIAMOND_BLOCK, Blocks.OBSIDIAN);
		assertEquals(PortalFrame.Kind.VANILLA, PortalFrame.classifyAt(level, BOTTOM_LEFT.west()));
		assertEquals(PortalFrame.Kind.VANILLA, PortalFrame.classifyAt(level, new BlockPos(100, 64, 100)));
	}

	@Test
	void kindTargets() {
		assertEquals(ResourceDimension.OVERWORLD, PortalFrame.Kind.SPARE.target());
		assertEquals(ResourceDimension.NETHER, PortalFrame.Kind.SPARE_NETHER.target());
		assertEquals(ResourceDimension.END, PortalFrame.Kind.SPARE_END.target());
		assertNull(PortalFrame.Kind.VANILLA.target());
		assertNull(PortalFrame.Kind.MIXED.target());
		assertTrue(PortalFrame.Kind.SPARE.isSpare());
		assertTrue(PortalFrame.Kind.SPARE_NETHER.isSpare());
		assertTrue(PortalFrame.Kind.SPARE_END.isSpare());
		assertFalse(PortalFrame.Kind.VANILLA.isSpare());
		assertFalse(PortalFrame.Kind.MIXED.isSpare());
	}

	@Test
	void sideFor() {
		for (ResourceDimension d : ResourceDimension.values()) {
			assertNotNull(PortalFrame.sideFor(d));
		}
		assertSame(Blocks.DIAMOND_BLOCK, PortalFrame.sideFor(ResourceDimension.OVERWORLD));
		assertSame(Blocks.ANCIENT_DEBRIS, PortalFrame.sideFor(ResourceDimension.NETHER));
		assertSame(Blocks.PURPUR_BLOCK, PortalFrame.sideFor(ResourceDimension.END));
	}
}
