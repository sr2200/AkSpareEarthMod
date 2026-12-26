package com.akf.sparearth.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

import static com.akf.sparearth.gametest.TestSupport.*;

/**
 * 滞在時間の制限。実時間で 1 分ずつ待つので、全体で 3 分ほどかかる。
 * 基本設計 T21（1 分版）・T25・T63・T65（ソロプレイ）・T67、詳細設計 D62。
 */
public class StayLimitGameTest implements FabricClientGameTest {
	private static final Vec3 ENTRY = new Vec3(8.5, -60, 8.5);
	/** 1 分の制限が切れるまで待つ最大 tick（実時間で数えるので、少し多めにする）。 */
	private static final int LIMIT_TIMEOUT = 20 * 80;

	@Override
	public void runTest(ClientGameTestContext ctx) {
		listenMessages(ctx);
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			server.runCommand("gamemode creative " + PLAYER);
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "stayLimitMinutes", 1, "stayCarryOver", false));

			// ---- T21・T25・T67：時間切れで入場した場所に戻る（ソロプレイの持ち主でも、デフォルトでは制限がかかる） ----
			enterFrom(ctx, server);
			long remaining = server.computeOnServer(s -> com.akf.sparearth.world.ResourceWorldManager.get(s, com.akf.sparearth.world.ResourceDimension.OVERWORLD)
					.stayTimer().remainingMs(player(s)));
			check(remaining > 30_000 && remaining <= 60_000, "remaining should be about 1 minute: " + remaining);
			playerCommand(ctx, "akspareearth info");
			waitForMessage(ctx, "残りの滞在時間", 100);
			waitForMessage(ctx, "あと 30 秒", LIMIT_TIMEOUT);
			waitOutside(server, LIMIT_TIMEOUT);
			waitForMessage(ctx, "滞在時間（1 分）が過ぎたため", 100);
			checkNear(position(server), ENTRY, 0.1, "position after the time limit");

			// ---- T63：死亡画面のまま時間切れになると、リスポーンする ----
			clearMessages();
			enterFrom(ctx, server);
			dieInResource(ctx, server);
			waitOutside(server, LIMIT_TIMEOUT);
			waitForMessage(ctx, "リスポーンしました", 100);
			waitRespawnedOnClient(ctx, server);

			// ---- T59：死亡画面のまま reset すると、リスポーンして外に出る。そのあと普通に入り直せる ----
			// （サーバーから生き返らせたあと、通信側のプレイヤーが古いままだと「すでに資源ワールドにいます」になる）
			enterFrom(ctx, server);
			dieInResource(ctx, server);
			server.runCommand("akspareearth reset");
			waitOutside(server, 200);
			waitRespawnedOnClient(ctx, server);
			server.runCommand("gamemode creative " + PLAYER);

			// ---- T65・D62：stayLimitExemptAdmins = true なら、ソロプレイの持ち主は数えない ----
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "stayLimitMinutes", 1, "stayLimitExemptAdmins", true));
			clearMessages();
			enterFrom(ctx, server);
			ctx.waitTicks(40);
			long exempt = server.computeOnServer(s -> com.akf.sparearth.world.ResourceWorldManager.get(s, com.akf.sparearth.world.ResourceDimension.OVERWORLD)
					.stayTimer().remainingMs(player(s)));
			check(exempt == -1, "exempt player should not be counted: " + exempt);
			playerCommand(ctx, "akspareearth info");
			waitForMessage(ctx, "滞在時間の制限：なし", 100);
			playerCommand(ctx, "akspareearth leave");
			waitOutside(server, 200);
		}
	}

	/** 資源ワールドの中で死なせて、死亡画面が出るのを待つ。 */
	private static void dieInResource(ClientGameTestContext ctx, TestServerContext server) {
		server.runCommand("gamemode survival " + PLAYER);
		// 次元を移った直後は、クライアントの読み込みが終わるまで無敵（バニラ）。終わってから /kill する
		server.waitFor(s -> !player(s).isChangingDimension() && player(s).connection.hasClientLoaded(), 200);
		server.runCommand("kill " + PLAYER);
		ctx.waitTicks(10);
		String afterKill = server.computeOnServer(s -> describe(player(s)));
		check(server.computeOnServer(s -> player(s).isDeadOrDying()), "player should be dead after /kill: " + afterKill);
		ctx.waitFor(mc -> mc.gui.screen() instanceof DeathScreen, 200);
	}

	/** クライアント側でも生き返り、死亡画面が閉じたか。サーバー側の通信のプレイヤーも新しいものか。 */
	private static void waitRespawnedOnClient(ClientGameTestContext ctx, TestServerContext server) {
		ctx.waitFor(mc -> !(mc.gui.screen() instanceof DeathScreen) && mc.player != null && mc.player.isAlive(), 200);
		// 通信側（connection.player）がプレイヤー一覧の新しいプレイヤーと同じか
		check(server.computeOnServer(s -> player(s).connection.player == player(s)),
				"connection.player should be the respawned player");
	}

	private static void enterFrom(ClientGameTestContext ctx, TestServerContext server) {
		server.runCommand("tp " + PLAYER + " " + ENTRY.x + " " + ENTRY.y + " " + ENTRY.z);
		ctx.waitTicks(5);
		playerCommand(ctx, "akspareearth enter");
		waitInResource(server);
	}
}
