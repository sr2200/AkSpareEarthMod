package com.akf.sparearth.gametest;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.data.ResourceWorldState;
import com.akf.sparearth.data.WorldStatus;
import com.akf.sparearth.world.ResourceDimension;
import com.akf.sparearth.world.ResourceWorldManager;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

import static com.akf.sparearth.gametest.TestSupport.*;

/**
 * 資源エンド。エンドでだけ作れる専用の枠（左右が紫珀ブロック）での入場・外側の島の出現位置・ドラゴンがいないこと・
 * 資源ワールド・資源ネザーとは別の世代管理。基本設計 T86〜T92 の一部。
 */
public class EndGameTest implements FabricClientGameTest {
	/** エンドに作る足場（外側の島ではなく、中央の島から離れた空中。ドラゴンが枠を壊さないように離す）。 */
	private static final int PLATFORM_Y = 79;
	/** エンドで立たせる場所。 */
	private static final Vec3 END_STAND = new Vec3(396.5, PLATFORM_Y + 1, 0.5);
	/** 資源エンド用の枠（左右が紫珀ブロック）の左下（下辺の左端）。エンドに作る。 */
	private static final BlockPos FRAME = new BlockPos(400, PLATFORM_Y + 1, 0);
	/** 黒曜石だけの枠。エンドでは火をつけてもポータルにならない（バニラどおり）。 */
	private static final BlockPos OBSIDIAN_FRAME = new BlockPos(406, PLATFORM_Y + 1, 0);
	/** 資源ワールド用の枠（左右がダイヤブロック）。エンドではポータルにならない。 */
	private static final BlockPos DIAMOND_FRAME = new BlockPos(412, PLATFORM_Y + 1, 0);
	/** 資源エンド用の枠を現世に作る位置（空中）。現世ではポータルにならない。 */
	private static final BlockPos OVERWORLD_FRAME = new BlockPos(11, 100, 5);
	/** 現世で立たせる場所（スーパーフラットの地表）。 */
	private static final Vec3 ENTRY = new Vec3(8.5, -60, 8.5);

	@Override
	public void runTest(ClientGameTestContext ctx) {
		listenMessages(ctx);
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			server.runCommand("gamemode creative " + PLAYER);
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "netherDeletionTiming", "MANUAL",
					"endDeletionTiming", "ON_EMPTY", "endEmptyGraceSeconds", 5));

			// ---- T87：資源エンド用の枠は現世ではポータルにならない ----
			buildFrame(server, Level.OVERWORLD, OVERWORLD_FRAME, "netherite_block", "purpur_block");
			server.runCommand(setblock(Level.OVERWORLD, OVERWORLD_FRAME.above(), "fire"));
			ctx.waitTicks(2);
			check(!isPortal(server, Level.OVERWORLD, OVERWORLD_FRAME.above()),
					"the end frame should not become a portal in the overworld");

			// エンドへ移って足場を作る
			server.runCommand("execute in minecraft:the_end run fill 394 " + PLATFORM_Y + " -3 418 " + PLATFORM_Y
					+ " 3 minecraft:end_stone");
			server.runCommand("execute in minecraft:the_end run tp " + PLAYER + " " + END_STAND.x + " " + END_STAND.y
					+ " " + END_STAND.z);
			server.waitFor(s -> player(s).level().dimension() == Level.END, 200);
			ctx.waitTicks(20);

			// ---- T86：エンドで資源エンド用の枠に火をつけるとポータルができる。T87：ほかの枠はできない ----
			buildFrame(server, Level.END, FRAME, "netherite_block", "purpur_block");
			server.runCommand(setblock(Level.END, FRAME.above(), "fire"));
			buildFrame(server, Level.END, OBSIDIAN_FRAME, "obsidian", "obsidian");
			server.runCommand(setblock(Level.END, OBSIDIAN_FRAME.above(), "fire"));
			buildFrame(server, Level.END, DIAMOND_FRAME, "netherite_block", "diamond_block");
			server.runCommand(setblock(Level.END, DIAMOND_FRAME.above(), "fire"));
			ctx.waitTicks(2);
			check(isPortal(server, Level.END, FRAME.above()), "end entry portal should be created in the end");
			check(!isPortal(server, Level.END, OBSIDIAN_FRAME.above()), "an obsidian portal should not be created in the end");
			check(!isPortal(server, Level.END, DIAMOND_FRAME.above()), "a resource world frame should not work in the end");

			// ---- T88：ポータルに入ると、外側の島の帰還用ポータルの中に出る。ドラゴンはいない ----
			Vec3 inPortal = new Vec3(FRAME.getX() + 0.5, FRAME.getY() + 1, FRAME.getZ() + 0.5);
			server.runCommand("execute in minecraft:the_end run tp " + PLAYER + " " + inPortal.x + " " + inPortal.y
					+ " " + inPortal.z);
			server.waitFor(EndGameTest::inEnd, CREATE_TIMEOUT);
			server.runOnServer(s -> {
				ResourceWorldState end = endState(s);
				check(end.status == WorldStatus.ACTIVE && end.generation == 1,
						"end should be generation 1: " + end.status + " " + end.generation);
				check(state(s).status == WorldStatus.NONE, "resource world should not be created: " + state(s).status);
				check(ResourceWorldManager.get(s, ResourceDimension.NETHER).state().status == WorldStatus.NONE,
						"resource nether should not be created");
				ServerLevel level = endManager(s).level();
				check(level.dimensionType() == s.getLevel(Level.END).dimensionType(),
						"resource end should use the end dimension type");
				check(level.getDragonFight() == null, "resource end should not have a dragon fight");
				check(level.getDragons().isEmpty(), "resource end should not have a dragon");
				check(end.returnPortal != null, "return portal should be recorded");
				check(level.getBlockState(end.returnPortal).is(Blocks.NETHER_PORTAL), "return portal should exist");
				check(level.getBlockState(end.returnPortal.west()).is(Blocks.PURPUR_BLOCK),
						"return portal sides should be purpur blocks");
				check(player(s).blockPosition().equals(end.returnPortal), "player should appear in the return portal");
				double distance = Math.hypot(end.returnPortal.getX(), end.returnPortal.getZ());
				check(distance >= 1000, "return portal should be on the outer islands: " + end.returnPortal);
				// 島が見つからなかったときは (1200, 64, 0) に足場を置く（詳細設計 6.2.2）。そこでなければ島の上
				check(!end.returnPortal.equals(new BlockPos(1200, 64, 0)),
						"return portal should stand on an island, not on the fallback platform: " + end.returnPortal);
			});
			waitForMessage(ctx, "資源エンド 第 1 世代に入りました", 100);
			ctx.waitTicks(60);
			check(server.computeOnServer(EndGameTest::inEnd), "should not be sent back right away");

			// ---- T89：中から資源ワールドには入れない。info は資源エンドのもの ----
			clearMessages();
			playerCommand(ctx, "akspareearth enter");
			waitForMessage(ctx, "すでに資源エンド 第 1 世代にいます", 100);
			playerCommand(ctx, "akspareearth info");
			waitForMessage(ctx, "―― 資源エンド 第 1 世代 ――", 100);

			// ---- T90：leave でエンドの入場用ポータルへ戻る。ON_EMPTY で資源エンドだけ消える ----
			playerCommand(ctx, "akspareearth leave");
			server.waitFor(s -> !inResource(s), 200);
			check(server.computeOnServer(s -> player(s).level().dimension() == Level.END), "should return to the end");
			checkNear(position(server), inPortal, 0.5, "should return into the entry portal");
			server.runCommand("execute in minecraft:the_end run tp " + PLAYER + " " + END_STAND.x + " " + END_STAND.y
					+ " " + END_STAND.z);
			waitForMessage(ctx, "資源エンド 第 1 世代に誰もいなくなりました", 100);
			server.waitFor(s -> endState(s).status == WorldStatus.NONE, 20 * 30);
			waitForMessage(ctx, "資源エンド 第 1 世代を削除しました", 100);

			// ---- T91：enter end で入る。reset end は資源エンドだけを作り直す ----
			server.runCommand("execute in minecraft:overworld run tp " + PLAYER + " " + ENTRY.x + " " + ENTRY.y + " " + ENTRY.z);
			server.waitFor(s -> player(s).level().dimension() == Level.OVERWORLD, 200);
			clearMessages();
			playerCommand(ctx, "akspareearth enter end");
			server.waitFor(EndGameTest::inEnd, CREATE_TIMEOUT);
			check(server.computeOnServer(s -> endState(s).generation == 2), "end should be generation 2");
			waitForMessage(ctx, "資源エンド 第 2 世代に入りました", 100);
			server.runCommand("akspareearth reset end");
			waitOutside(server, 200);
			checkNear(position(server), ENTRY, 0.5, "should return to the entry point");
			server.waitFor(s -> endState(s).status == WorldStatus.NONE, 20 * 30);
			check(server.computeOnServer(s -> state(s).status == WorldStatus.NONE), "the resource world should stay untouched");
		}
	}

	private static boolean inEnd(MinecraftServer server) {
		ServerPlayer player = server.getPlayerList().getPlayerByName(PLAYER);
		return player != null && ModConstants.RESOURCE_END.equals(player.level().dimension());
	}

	private static ResourceWorldManager endManager(MinecraftServer server) {
		return ResourceWorldManager.get(server, ResourceDimension.END);
	}

	private static ResourceWorldState endState(MinecraftServer server) {
		return endManager(server).state();
	}

	/** 上辺・下辺が topBottom、左辺・右辺が sides の枠（内側 2×3）。bottomLeft は下辺の左端。 */
	private static void buildFrame(TestServerContext server, ResourceKey<Level> dimension, BlockPos bottomLeft,
								   String topBottom, String sides) {
		for (int i = 0; i < 2; i++) {
			server.runCommand(setblock(dimension, bottomLeft.offset(i, 0, 0), topBottom));
			server.runCommand(setblock(dimension, bottomLeft.offset(i, 4, 0), topBottom));
		}
		for (int j = 1; j <= 3; j++) {
			server.runCommand(setblock(dimension, bottomLeft.offset(-1, j, 0), sides));
			server.runCommand(setblock(dimension, bottomLeft.offset(2, j, 0), sides));
		}
	}

	private static String setblock(ResourceKey<Level> dimension, BlockPos pos, String block) {
		return "execute in " + dimension.identifier() + " run setblock " + pos.getX() + " " + pos.getY() + " " + pos.getZ()
				+ " minecraft:" + block;
	}

	private static boolean isPortal(TestServerContext server, ResourceKey<Level> dimension, BlockPos pos) {
		return server.computeOnServer(s -> s.getLevel(dimension).getBlockState(pos).is(Blocks.NETHER_PORTAL));
	}
}
