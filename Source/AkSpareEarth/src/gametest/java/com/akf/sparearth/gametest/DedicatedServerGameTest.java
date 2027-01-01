package com.akf.sparearth.gametest;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.command.SpareEarthPermissions;
import com.akf.sparearth.data.WorldStatus;
import com.akf.sparearth.world.ResourceDimension;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

import static com.akf.sparearth.gametest.TestSupport.*;

/**
 * 専用サーバー（同じプロセスの中で動かす）につないだときの、権限・切断・英語の表示。
 * 基本設計 T9（専用サーバー）・T51・T66・T108〜T110、T93 の一部。
 */
public class DedicatedServerGameTest implements FabricClientGameTest {
	private static final String ENTER = "akspareearth enter";

	@Override
	public void runTest(ClientGameTestContext ctx) {
		listenMessages(ctx);
		try (TestDedicatedServerContext server = ctx.worldBuilder().createServer()) {
			writeConfig(server, Map.of("deletionTiming", "MANUAL"));
			Vec3 entry;
			try (TestDedicatedServerConnection connection = server.connect()) {
				connection.waitForChunksRender();
				server.runCommand("gamemode creative " + PLAYER);
				ctx.waitTicks(10);

				// ---- T108：権限の無い人は、入れるが、管理者のコマンドは使えない ----
				check(!isAdmin(server), "a player on a dedicated server should not be an administrator");
				entry = position(server);
				playerCommand(ctx, ENTER);
				waitInResource(server);
				waitForMessage(ctx, "資源ワールド 第 1 世代に入りました", 100);
				playerCommand(ctx, "akspareearth name 勝手な名前");
				playerCommand(ctx, "akspareearth lifetime 1");
				playerCommand(ctx, "akspareearth reset");
				ctx.waitTicks(40);
				check(server.computeOnServer(s -> state(s).customName == null && state(s).expireAt == null),
						"a player without permission should not rename the world or change its lifetime");
				check(server.computeOnServer(s -> state(s).status == WorldStatus.ACTIVE && state(s).generation == 1),
						"a player without permission should not reset the world");
				clearMessages();
			}

			// ---- T109：中にいるまま切断して入り直すと、入場した場所に戻っている（サーバーは動いたまま） ----
			server.waitFor(s -> s.getPlayerList().getPlayerCount() == 0, 200);
			try (TestDedicatedServerConnection connection = server.connect()) {
				connection.waitForChunksRender();
				check(server.computeOnServer(TestSupport::outsideAndAlive), "should be outside after reconnecting");
				checkNear(position(server), entry, 0.1, "position after reconnecting");
				waitForMessage(ctx, "資源ワールド 第 1 世代でログアウトしたため、入場した場所に戻りました", 100);

				// ---- T108：enterPermissionLevel = 2 なら、権限の無い人は入れない。権限を付けると入れる ----
				writeConfig(server, Map.of("deletionTiming", "MANUAL", "enterPermissionLevel", 2));
				playerCommand(ctx, ENTER);
				ctx.waitTicks(100);
				check(server.computeOnServer(TestSupport::outsideAndAlive), "enter should need permission level 2");

				// ---- T51：入場用ポータルでも入れない ----
				BlockPos portal = new BlockPos(11, 101, 5);
				lightFrame(server, Level.OVERWORLD, portal, 2, 3, "netherite_block", "diamond_block");
				server.runOnServer(s -> player(s).setPortalCooldown(0));
				stepInto(server, Level.OVERWORLD, portal);
				waitForMessage(ctx, "に入る権限がありません", 200);
				check(server.computeOnServer(TestSupport::outsideAndAlive), "the portal should need permission level 2");
				server.runCommand("tp " + PLAYER + " " + entry.x + " " + entry.y + " " + entry.z);
				server.runCommand("op " + PLAYER);
				ctx.waitTicks(10);
				check(isAdmin(server), "an operator should be an administrator");

				// ---- T66：除外されていた人が管理者・スペクテイターでなくなると、その時点から数える ----
				writeConfig(server, Map.of("deletionTiming", "MANUAL", "stayLimitExemptAdmins", true));
				playerCommand(ctx, ENTER);
				waitInResource(server);
				ctx.waitTicks(40);
				// スペクテイターの間にポータルのクールダウンが切れて外へ出ないように、帰還用ポータルから離す
				BlockPos away = server.computeOnServer(s -> state(s).returnPortal);
				teleport(server, ModConstants.RESOURCE_LEVEL, away.getX() + 0.5, away.getY(), away.getZ() + 1.5);
				check(!counting(server), "an operator should not be counted");
				server.runCommand("deop " + PLAYER);
				server.waitFor(DedicatedServerGameTest::isCounting, 100);
				server.runCommand("gamemode spectator " + PLAYER);
				server.waitFor(s -> !isCounting(s), 100);
				server.runCommand("gamemode creative " + PLAYER);
				server.waitFor(DedicatedServerGameTest::isCounting, 100);
				server.runCommand("op " + PLAYER);
				playerCommand(ctx, "akspareearth leave");
				waitOutside(server, 200);

				// ---- T110：英語のクライアントでは、名前も含めて全部英語で出る（設定の書式がデフォルトのとき） ----
				useLanguage(ctx, "en_us");
				clearMessages();
				playerCommand(ctx, ENTER);
				waitInResource(server);
				waitForMessage(ctx, "You entered Resource World #1", 100);
				playerCommand(ctx, "akspareearth info");
				ctx.waitTicks(20);
				playerCommand(ctx, "akspareearth leave");
				waitOutside(server, 200);
				playerCommand(ctx, "akspareearth reset");
				waitForMessage(ctx, "Resource World #1", 200);
				server.waitFor(s -> state(s).status == WorldStatus.NONE, 20 * 30);
				ctx.waitTicks(20);
				check(japaneseMessages().isEmpty(), "Japanese text on an English client: " + japaneseMessages());
			}
		} finally {
			useLanguage(ctx, "ja_jp");
		}
	}

	private static boolean isCounting(MinecraftServer server) {
		return manager(server, ResourceDimension.OVERWORLD).stayTimer().remainingMs(player(server)) >= 0;
	}

	private static boolean counting(TestDedicatedServerContext server) {
		return server.computeOnServer(DedicatedServerGameTest::isCounting);
	}

	private static boolean isAdmin(TestDedicatedServerContext server) {
		return server.computeOnServer(s -> SpareEarthPermissions.isAdmin(player(s).createCommandSourceStack()));
	}
}
