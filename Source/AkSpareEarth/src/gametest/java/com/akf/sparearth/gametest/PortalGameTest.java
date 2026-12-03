package com.akf.sparearth.gametest;

import com.akf.sparearth.world.ResourceWorldManager;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

import static com.akf.sparearth.gametest.TestSupport.*;

/**
 * 入場用ポータル・帰還用ポータル。
 * 基本設計 T37〜T40・T43（掘る・爆発）・T45 の一部、詳細設計 D45。
 */
public class PortalGameTest implements FabricClientGameTest {
	/** 入場用ポータルの枠の左下（下辺の左端の 1 つ右）。空中に作り、地形の影響を受けないようにする。 */
	private static final BlockPos FRAME = new BlockPos(11, 100, 5);
	/** 素材を混ぜた枠（片側が黒曜石）。 */
	private static final BlockPos MIXED_FRAME = new BlockPos(21, 100, 5);

	@Override
	public void runTest(ClientGameTestContext ctx) {
		listenMessages(ctx);
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			server.runCommand("gamemode creative " + PLAYER);
			writeConfig(server, Map.of("deletionTiming", "MANUAL"));

			// ---- T37：枠を作って火をつける ----
			buildFrame(server, FRAME, Blocks.DIAMOND_BLOCK);
			server.runCommand(setblock(FRAME.above(), "fire"));
			ctx.waitTicks(2);
			check(isPortal(server, FRAME.above()) && isPortal(server, FRAME.offset(1, 3, 0)),
					"entry portal should be created");

			// ---- T40：片側を黒曜石にした枠ではできない ----
			buildFrame(server, MIXED_FRAME, Blocks.OBSIDIAN);
			server.runCommand(setblock(MIXED_FRAME.above(), "fire"));
			ctx.waitTicks(2);
			check(!isPortal(server, MIXED_FRAME.above()), "mixed frame should not become a portal");

			// ---- T45：アイテムはどこへも移動しない ----
			// ポータルの右上に浮かべる（あとでプレイヤーが入る左下からは拾えない距離）
			server.runCommand("summon item " + (FRAME.getX() + 1.5) + " " + (FRAME.getY() + 3.5) + " " + (FRAME.getZ() + 0.5)
					+ " {Item:{id:\"minecraft:cobblestone\",count:1},NoGravity:1b,PickupDelay:32767s}");
			ctx.waitTicks(40);
			check(server.computeOnServer(s -> s.overworld().getEntities(EntityTypes.ITEM, new AABB(FRAME).inflate(4),
					e -> true).size() == 1), "the item should stay at the entry portal");

			// ---- T38：ポータルに入ると資源ワールドの帰還用ポータルの中に出る ----
			Vec3 inPortal = new Vec3(FRAME.getX() + 0.5, FRAME.getY() + 1, FRAME.getZ() + 0.5);
			server.runCommand("tp " + PLAYER + " " + inPortal.x + " " + inPortal.y + " " + inPortal.z);
			waitInResource(server);
			BlockPos returnPortal = server.computeOnServer(s -> state(s).returnPortal);
			check(returnPortal != null, "return portal should be recorded");
			check(server.computeOnServer(s -> player(s).blockPosition().equals(returnPortal)),
					"player should appear in the return portal");
			ctx.waitTicks(100);
			check(server.computeOnServer(TestSupport::inResource), "should not be sent back right away");

			// ---- T43：帰還用ポータルは掘れない・爆発で壊れない ----
			BlockPos frameBlock = returnPortal.below();             // 下辺のネザライトブロック
			BlockPos sideBlock = returnPortal.west();               // 左辺のダイヤブロック
			boolean destroyed = server.computeOnServer(s -> player(s).gameMode.destroyBlock(frameBlock));
			check(!destroyed, "return portal frame should not be breakable");
			server.runCommand("execute in ak_spare_earth:resource run summon tnt "
					+ (sideBlock.getX() - 0.5) + " " + (sideBlock.getY() + 1) + " " + (sideBlock.getZ() + 0.5) + " {fuse:0}");
			ctx.waitTicks(10);
			server.runOnServer(s -> {
				ServerLevel level = ResourceWorldManager.get(s, com.akf.sparearth.world.ResourceDimension.OVERWORLD).level();
				check(level.getBlockState(frameBlock).is(Blocks.NETHERITE_BLOCK), "bottom frame should remain");
				check(level.getBlockState(sideBlock).is(Blocks.DIAMOND_BLOCK), "side frame should remain");
				check(level.getBlockState(returnPortal).is(Blocks.NETHER_PORTAL), "portal blocks should remain");
			});

			// ---- T39：帰還用ポータルから一度出て入り直すと、入場用ポータルの中に戻る ----
			// 帰還用ポータルは X 軸向きで、前後 1 マスに足場がある（ReturnPortal）
			server.runCommand("execute in ak_spare_earth:resource run tp " + PLAYER + " " + (returnPortal.getX() + 0.5) + " " + returnPortal.getY() + " "
					+ (returnPortal.getZ() + 1.5));
			ctx.waitTicks(20 * 16);   // ポータルのクールダウン（300 tick）が切れるまで外で待つ
			server.runCommand("execute in ak_spare_earth:resource run tp " + PLAYER + " " + (returnPortal.getX() + 0.5) + " " + returnPortal.getY() + " "
					+ (returnPortal.getZ() + 0.5));
			waitOutside(server, 20 * 20);
			checkNear(position(server), inPortal, 0.5, "should return into the entry portal");
			ctx.waitTicks(100);
			check(server.computeOnServer(s -> !inResource(s)), "should not enter again until leaving the portal");
		}
	}

	/** 上辺・下辺がネザライトブロック、左辺・右辺が side の枠（内側 2×3）。四隅は空ける。 */
	private static void buildFrame(TestServerContext server, BlockPos bottomLeft, Block rightSide) {
		for (int i = 0; i < 2; i++) {
			server.runCommand(setblock(bottomLeft.offset(i, 0, 0), "netherite_block"));
			server.runCommand(setblock(bottomLeft.offset(i, 4, 0), "netherite_block"));
		}
		String right = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(rightSide).getPath();
		for (int j = 1; j <= 3; j++) {
			server.runCommand(setblock(bottomLeft.offset(-1, j, 0), "diamond_block"));
			server.runCommand(setblock(bottomLeft.offset(2, j, 0), right));
		}
	}

	private static String setblock(BlockPos pos, String block) {
		return "setblock " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " minecraft:" + block;
	}

	private static boolean isPortal(TestServerContext server, BlockPos pos) {
		return server.computeOnServer(s -> s.overworld().getBlockState(pos).is(Blocks.NETHER_PORTAL));
	}
}
