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
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static com.akf.sparearth.gametest.TestSupport.*;

/**
 * 資源ネザーの決まりごと。保存ファイル・リスポーンアンカー・死亡・ログアウト・滞在時間・netherEnabled。
 * 滞在時間で実時間を 1 分待つので、全体で 2 分ほどかかる。
 * 基本設計 T79〜T81、詳細設計 D66 の一部。
 */
public class NetherRulesGameTest implements FabricClientGameTest {
	/** 入場する前に立たせる場所（スーパーフラットの地表）。 */
	private static final Vec3 ENTRY = new Vec3(8.5, -60, 8.5);
	/** 資源ネザー用の入場用ポータルの枠の左下（下辺の左端）。空中に作る。 */
	private static final BlockPos FRAME = new BlockPos(11, 100, 5);
	/** 1 分の制限が切れるまで待つ最大 tick（実時間で数えるので、少し多めにする）。 */
	private static final int LIMIT_TIMEOUT = 20 * 80;

	@Override
	public void runTest(ClientGameTestContext ctx) {
		listenMessages(ctx);
		TestWorldSave save;
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			server.runCommand("gamemode creative " + PLAYER);
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "netherDeletionTiming", "MANUAL"));

			// ---- D66：資源ネザーの状態は nether_state.dat に別に保存する ----
			enterNetherFrom(ctx, server);
			// save-all は専用サーバーにしか無いので、直接保存する（suppressLog, flush, force）
			server.runOnServer(s -> s.saveEverything(true, true, true));
			// 世代のフォルダーではなく、ワールドの data/ak_spare_earth/ に置く。書き込みは別のスレッドなので待つ
			server.waitFor(s -> Files.isRegularFile(stateFile(s, "nether_state.dat")), 200);
			check(server.computeOnServer(s -> !Files.exists(netherManager(s).directory().resolve("nether_state.dat"))),
					"nether_state.dat should not be in the generation's folder");

			// ---- T79：資源ネザーのリスポーンアンカー。充電はできるが、デフォルトではリスポーン地点にならない ----
			BlockPos anchor = server.computeOnServer(s -> placeAnchor(s));
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = netherManager(s).level();
				RespawnAnchorBlock.charge(p, level, anchor, level.getBlockState(anchor));
				int charges = level.getBlockState(anchor).getValue(RespawnAnchorBlock.CHARGE);
				check(charges == 1, "anchor should be charged: " + charges);
				useAnchor(s, anchor);
				check(p.getRespawnConfig() == null, "anchor should not set the respawn point: " + p.getRespawnConfig());
				check(level.getBlockState(anchor).is(Blocks.RESPAWN_ANCHOR), "anchor should not explode in the resource nether");
			});
			// allowSetRespawnInResourceWorld = true なら設定される
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "netherDeletionTiming", "MANUAL",
					"allowSetRespawnInResourceWorld", true));
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				useAnchor(s, anchor);
				ServerPlayer.RespawnConfig config = p.getRespawnConfig();
				check(config != null && ModConstants.RESOURCE_NETHER.equals(config.respawnData().dimension()),
						"anchor should set the respawn point when allowed: " + config);
				p.setRespawnPosition(null, false);  // 後の死亡のテストで使わないように戻す
			});
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "netherDeletionTiming", "MANUAL"));

			// ---- T81（死亡）：資源ネザーで死んでリスポーンすると、外のリスポーン地点に出る ----
			dieInNether(ctx, server);
			ctx.runOnClient(mc -> mc.player.respawn());
			waitOutside(server, 200);
			ctx.waitFor(mc -> !(mc.gui.screen() instanceof DeathScreen) && mc.player != null && mc.player.isAlive(), 200);
			server.runOnServer(s -> {
				check(player(s).level().dimension() == Level.OVERWORLD, "should respawn in the overworld: " + describe(player(s)));
				check(!netherState(s).entryPoints.containsKey(player(s).getUUID()), "entry point should be removed after respawning");
				check(netherState(s).status == WorldStatus.ACTIVE, "the nether should stay (MANUAL)");
			});
			server.runCommand("gamemode creative " + PLAYER);

			// ---- T81（ログアウト）：資源ネザーにいる状態でワールドを閉じる ----
			clearMessages();
			enterNetherFrom(ctx, server);
		}

		// 開き直すと、入場した場所にいて、資源ネザーの名前で通知が出る
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			check(server.computeOnServer(s -> player(s).level().dimension() == Level.OVERWORLD),
					"should be in the overworld after reopening");
			checkNear(position(server), ENTRY, 0.1, "position after reopening");
			waitForMessage(ctx, "資源ネザー 第 1 世代でログアウトしたため、入場した場所に戻りました", 100);

			// ---- T81（滞在時間）：netherStayLimitMinutes = 1 で、時間切れになると入場した場所に戻る ----
			// 資源ワールドの stayLimitMinutes は効かない（0 = 無制限にしておく）
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "netherDeletionTiming", "MANUAL",
					"stayLimitMinutes", 0, "netherStayLimitMinutes", 1, "stayCarryOver", false));
			clearMessages();
			enterNetherFrom(ctx, server);
			long remaining = server.computeOnServer(s -> netherManager(s).stayTimer().remainingMs(player(s)));
			check(remaining > 30_000 && remaining <= 60_000, "remaining should be about 1 minute: " + remaining);
			waitOutside(server, LIMIT_TIMEOUT);
			waitForMessage(ctx, "滞在時間（1 分）が過ぎたため", 100);
			checkNear(position(server), ENTRY, 0.1, "position after the time limit");

			// ---- T80：資源ネザーにいる状態で netherEnabled = false にして reload する ----
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "netherDeletionTiming", "MANUAL",
					"netherStayLimitMinutes", 0));
			enterNetherFrom(ctx, server);
			clearMessages();
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "netherDeletionTiming", "MANUAL",
					"netherStayLimitMinutes", 0, "netherEnabled", false));
			waitOutside(server, 200);
			checkNear(position(server), ENTRY, 0.1, "should return to the entry point when disabled");
			server.waitFor(s -> netherState(s).status == WorldStatus.NONE, 20 * 30);
			check(server.computeOnServer(s -> state(s).status == WorldStatus.NONE && state(s).generation == 0),
					"the resource world should not be touched");

			// enter nether では入れない
			clearMessages();
			playerCommand(ctx, "akspareearth enter nether");
			waitForMessage(ctx, "資源ネザーは設定で使えなくなっています", 100);
			ctx.waitTicks(20);
			check(server.computeOnServer(s -> !inResource(s) && netherState(s).status == WorldStatus.NONE),
					"should not enter the disabled nether by command");

			// 資源ネザー用のポータルでも入れない
			clearMessages();
			buildFrame(server, FRAME);
			server.runCommand(setblock(FRAME.offset(0, 1, 0), "fire"));
			ctx.waitTicks(2);
			check(server.computeOnServer(s -> s.overworld().getBlockState(FRAME.above()).is(Blocks.NETHER_PORTAL)),
					"nether entry portal should still be created");
			Vec3 inPortal = new Vec3(FRAME.getX() + 0.5, FRAME.getY() + 1, FRAME.getZ() + 0.5);
			server.runCommand("tp " + PLAYER + " " + inPortal.x + " " + inPortal.y + " " + inPortal.z);
			waitForMessage(ctx, "資源ネザーは設定で使えなくなっています", 200);
			check(server.computeOnServer(s -> !inResource(s) && netherState(s).status == WorldStatus.NONE),
					"should not enter the disabled nether by the portal");
		}
	}

	private static void enterNetherFrom(ClientGameTestContext ctx, TestServerContext server) {
		server.runCommand("tp " + PLAYER + " " + ENTRY.x + " " + ENTRY.y + " " + ENTRY.z);
		ctx.waitTicks(5);
		playerCommand(ctx, "akspareearth enter nether");
		server.waitFor(NetherRulesGameTest::inNether, CREATE_TIMEOUT);
	}

	/** 資源ネザーの中で死なせて、死亡画面が出るのを待つ。 */
	private static void dieInNether(ClientGameTestContext ctx, TestServerContext server) {
		server.runCommand("gamemode survival " + PLAYER);
		// 次元を移った直後は、クライアントの読み込みが終わるまで無敵（バニラ）。終わってから /kill する
		server.waitFor(s -> !player(s).isChangingDimension() && player(s).connection.hasClientLoaded(), 200);
		server.runCommand("kill " + PLAYER);
		ctx.waitTicks(10);
		String afterKill = server.computeOnServer(s -> describe(player(s)));
		check(server.computeOnServer(s -> player(s).isDeadOrDying()), "player should be dead after /kill: " + afterKill);
		ctx.waitFor(mc -> mc.gui.screen() instanceof DeathScreen, 200);
	}

	/** プレイヤーの隣（帰還用ポータルの外）に充電していないリスポーンアンカーを置き、その位置を返す。 */
	private static BlockPos placeAnchor(MinecraftServer server) {
		ServerLevel level = netherManager(server).level();
		BlockPos pos = player(server).blockPosition().north(2);
		level.setBlockAndUpdate(pos, Blocks.RESPAWN_ANCHOR.defaultBlockState());
		return pos;
	}

	/** 物を持たずにアンカーを右クリックしたことにする（サーバー側で呼ぶ）。 */
	private static void useAnchor(MinecraftServer server, BlockPos pos) {
		ServerLevel level = netherManager(server).level();
		BlockState state = level.getBlockState(pos);
		state.useWithoutItem(level, player(server), new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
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

	private static Path stateFile(MinecraftServer server, String name) {
		return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(ModConstants.MOD_ID).resolve(name);
	}

	/** 上辺・下辺がネザライトブロック、左辺・右辺が古代の残骸の枠（内側 2×3）。bottomLeft は下辺の左端。 */
	private static void buildFrame(TestServerContext server, BlockPos bottomLeft) {
		for (int i = 0; i < 2; i++) {
			server.runCommand(setblock(bottomLeft.offset(i, 0, 0), "netherite_block"));
			server.runCommand(setblock(bottomLeft.offset(i, 4, 0), "netherite_block"));
		}
		for (int j = 1; j <= 3; j++) {
			server.runCommand(setblock(bottomLeft.offset(-1, j, 0), "ancient_debris"));
			server.runCommand(setblock(bottomLeft.offset(2, j, 0), "ancient_debris"));
		}
	}

	private static String setblock(BlockPos pos, String block) {
		return "setblock " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " minecraft:" + block;
	}
}
