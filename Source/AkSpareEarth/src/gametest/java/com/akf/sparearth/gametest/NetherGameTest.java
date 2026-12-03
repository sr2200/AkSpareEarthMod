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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

import static com.akf.sparearth.gametest.TestSupport.*;

/**
 * 資源ネザー。専用の枠（左右が古代の残骸）での入場・帰還用ポータル・ネザーの地形・資源ワールドとは別の世代管理。
 * 基本設計 T73〜T78、詳細設計 D66〜D68 の一部。
 */
public class NetherGameTest implements FabricClientGameTest {
	/** 資源ネザー用の入場用ポータルの枠の左下（下辺の左端）。空中に作る。 */
	private static final BlockPos FRAME = new BlockPos(11, 100, 5);
	/** 左右の素材を混ぜた枠（左がダイヤブロック、右が古代の残骸）。 */
	private static final BlockPos MIXED_FRAME = new BlockPos(21, 100, 5);
	/** 入場する前に立たせる場所（スーパーフラットの地表）。 */
	private static final Vec3 ENTRY = new Vec3(8.5, -60, 8.5);

	@Override
	public void runTest(ClientGameTestContext ctx) {
		listenMessages(ctx);
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			server.runCommand("gamemode creative " + PLAYER);
			// 資源ワールドは MANUAL、資源ネザーは ON_EMPTY（別々の設定が効くこと）
			writeConfig(server, Map.of("deletionTiming", "MANUAL",
					"netherDeletionTiming", "ON_EMPTY", "netherEmptyGraceSeconds", 5));

			// ---- T73：資源ネザー用の枠に火をつけるとポータルができる。混ぜた枠ではできない ----
			buildFrame(server, FRAME, "ancient_debris", "ancient_debris");
			server.runCommand(setblock(FRAME.offset(0, 1, 0), "fire"));
			ctx.waitTicks(2);
			check(isPortal(server, FRAME.above()), "nether entry portal should be created");
			buildFrame(server, MIXED_FRAME, "diamond_block", "ancient_debris");
			server.runCommand(setblock(MIXED_FRAME.offset(0, 1, 0), "fire"));
			ctx.waitTicks(2);
			check(!isPortal(server, MIXED_FRAME.above()), "a frame mixing diamond and ancient debris should not become a portal");

			// ---- T74：ポータルに入ると資源ネザーの帰還用ポータルの中に出る ----
			Vec3 inPortal = new Vec3(FRAME.getX() + 0.5, FRAME.getY() + 1, FRAME.getZ() + 0.5);
			server.runCommand("tp " + PLAYER + " " + inPortal.x + " " + inPortal.y + " " + inPortal.z);
			server.waitFor(NetherGameTest::inNether, CREATE_TIMEOUT);
			server.runOnServer(s -> {
				ResourceWorldState nether = netherState(s);
				check(nether.status == WorldStatus.ACTIVE && nether.generation == 1,
						"nether should be generation 1: " + nether.status + " " + nether.generation);
				// 資源ワールドは作られない（世代は別）
				check(state(s).status == WorldStatus.NONE && state(s).generation == 0,
						"resource world should not be created: " + state(s).status);
				ServerLevel level = netherManager(s).level();
				check(level.dimensionType().hasCeiling(), "resource nether should use the nether dimension type");
				check(nether.returnPortal != null, "return portal should be recorded");
				check(level.getBlockState(nether.returnPortal).is(Blocks.NETHER_PORTAL), "return portal should exist");
				check(level.getBlockState(nether.returnPortal.west()).is(Blocks.ANCIENT_DEBRIS),
						"return portal sides should be ancient debris");
				check(player(s).blockPosition().equals(nether.returnPortal), "player should appear in the return portal");
				int y = nether.returnPortal.getY();
				check(y > level.getSeaLevel() && y < 120, "return portal should be inside the nether caves: " + y);
			});
			waitForMessage(ctx, "資源ネザー 第 1 世代に入りました", 100);
			ctx.waitTicks(60);
			check(server.computeOnServer(NetherGameTest::inNether), "should not be sent back right away");

			// ---- T75：中から資源ワールドには入れない。info は資源ネザーのもの ----
			clearMessages();
			playerCommand(ctx, "akspareearth enter");
			waitForMessage(ctx, "すでに資源ネザー 第 1 世代にいます", 100);
			playerCommand(ctx, "akspareearth info");
			waitForMessage(ctx, "―― 資源ネザー 第 1 世代 ――", 100);

			// ---- T76：leave で入場用ポータルへ戻る。ON_EMPTY で資源ネザーだけ消える ----
			playerCommand(ctx, "akspareearth leave");
			server.waitFor(s -> !inResource(s), 200);
			checkNear(position(server), inPortal, 0.5, "should return into the entry portal");
			server.runCommand("tp " + PLAYER + " " + ENTRY.x + " " + ENTRY.y + " " + ENTRY.z);
			waitForMessage(ctx, "資源ネザー 第 1 世代に誰もいなくなりました", 100);
			server.waitFor(s -> netherState(s).status == WorldStatus.NONE, 20 * 30);
			waitForMessage(ctx, "資源ネザー 第 1 世代を削除しました", 100);

			// ---- T77：コマンドで入る。資源ワールドとは別に、それぞれ作られる ----
			playerCommand(ctx, "akspareearth enter");
			waitInResource(server);
			check(server.computeOnServer(s -> state(s).generation == 1 && netherState(s).status == WorldStatus.NONE),
					"entering the resource world should not create the nether");
			playerCommand(ctx, "akspareearth leave");
			waitOutside(server, 200);
			clearMessages();
			playerCommand(ctx, "akspareearth enter nether");
			server.waitFor(NetherGameTest::inNether, CREATE_TIMEOUT);
			check(server.computeOnServer(s -> netherState(s).generation == 2), "nether should be generation 2");
			waitForMessage(ctx, "資源ネザー 第 2 世代に入りました", 100);

			// ---- T78：reset nether は資源ネザーだけを作り直す ----
			server.runCommand("akspareearth reset nether");
			waitOutside(server, 200);
			checkNear(position(server), ENTRY, 0.5, "should return to the entry point");
			server.waitFor(s -> netherState(s).status == WorldStatus.NONE, 20 * 30);
			check(server.computeOnServer(s -> state(s).status == WorldStatus.ACTIVE),
					"the resource world should stay active");
			check(server.computeOnServer(s -> player(s).level().dimension() == Level.OVERWORLD), "should be in the overworld");
		}
	}

	private static boolean inNether(MinecraftServer server) {
		ServerPlayer player = server.getPlayerList().getPlayerByName(PLAYER);
		return player != null && ModConstants.RESOURCE_NETHER.equals(player.level().dimension());
	}

	private static ResourceWorldManager netherManager(MinecraftServer server) {
		return ResourceWorldManager.get(server, ResourceDimension.NETHER);
	}

	private static ResourceWorldState netherState(MinecraftServer server) {
		return netherManager(server).state();
	}

	/** 上辺・下辺がネザライトブロック、左辺・右辺が left / right の枠（内側 2×3）。bottomLeft は下辺の左端。 */
	private static void buildFrame(TestServerContext server, BlockPos bottomLeft, String left, String right) {
		for (int i = 0; i < 2; i++) {
			server.runCommand(setblock(bottomLeft.offset(i, 0, 0), "netherite_block"));
			server.runCommand(setblock(bottomLeft.offset(i, 4, 0), "netherite_block"));
		}
		for (int j = 1; j <= 3; j++) {
			server.runCommand(setblock(bottomLeft.offset(-1, j, 0), left));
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
