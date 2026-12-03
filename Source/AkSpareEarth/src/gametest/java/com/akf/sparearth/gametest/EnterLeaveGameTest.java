package com.akf.sparearth.gametest;

import com.akf.sparearth.data.ResourceWorldState;
import com.akf.sparearth.data.WorldStatus;
import com.akf.sparearth.world.ResourceWorldManager;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

import static com.akf.sparearth.gametest.TestSupport.*;

/**
 * コマンドでの入場・退出、ON_EMPTY の予告と削除、ワールドを閉じたときの強制転送。
 * 基本設計 T1・T3・T9・T16（向き）・T29・T60・T71、詳細設計 D58 の一部・D64。
 */
public class EnterLeaveGameTest implements FabricClientGameTest {
	/** 入場する前に立たせる場所（スーパーフラットの地表）。 */
	private static final Vec3 ENTRY = new Vec3(8.5, -60, 8.5);

	@Override
	public void runTest(ClientGameTestContext ctx) {
		listenMessages(ctx);
		TestWorldSave save;
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			server.runCommand("gamemode creative " + PLAYER);
			writeConfig(server, Map.of("deletionTiming", "ON_EMPTY", "emptyGraceSeconds", 5));

			// ---- T1：enter ----
			server.runCommand("tp " + PLAYER + " " + ENTRY.x + " " + ENTRY.y + " " + ENTRY.z + " 90 0");
			ctx.waitTicks(5);
			playerCommand(ctx, "akspareearth enter");
			waitInResource(server);
			server.runOnServer(s -> {
				ResourceWorldState state = state(s);
				check(state.status == WorldStatus.ACTIVE, "status should be ACTIVE: " + state.status);
				check(state.generation == 1, "first generation should be 1: " + state.generation);  // 作るときに 1 増やす（詳細設計 8.2）
				check(state.spawnPos != null && state.returnPortal != null, "spawnPos / returnPortal should be set");
				var level = ResourceWorldManager.get(s, com.akf.sparearth.world.ResourceDimension.OVERWORLD).level();
				check(level.getBlockState(state.returnPortal).is(Blocks.NETHER_PORTAL), "return portal should exist");
				// T29：現世がスーパーフラットでも、資源ワールドは標準の地形（地表が y=-60 より高い）
				check(state.spawnPos.getY() > -50, "resource world should not be superflat: " + state.spawnPos);
				// 出現位置は帰還用ポータルの中（spawnSpreadRadius = 0）
				check(player(s).blockPosition().equals(state.returnPortal), "player should appear in the return portal");
			});
			waitForMessage(ctx, "資源ワールド 第 1 世代に入りました", 100);  // 名前はデフォルトの書式

			// ---- T71：name で今の世代に名前を付ける ----
			server.runCommand("akspareearth name 鉱山 その1");
			server.runOnServer(s -> {
				check("鉱山 その1".equals(state(s).customName), "customName should be set: " + state(s).customName);
				String name = ResourceWorldManager.get(s, com.akf.sparearth.world.ResourceDimension.OVERWORLD).displayName().getString();
				check("鉱山 その1".equals(name), "displayName should be the custom name: " + name);
			});

			// ---- leave：入場した場所へ、同じ向きで戻る ----
			playerCommand(ctx, "akspareearth leave");
			waitOutside(server, 200);
			checkNear(position(server), ENTRY, 0.1, "position after leave");
			float yaw = server.computeOnServer(s -> player(s).getYRot());
			check(Math.abs(yaw - 90) < 0.5, "yaw should be restored: " + yaw);
			check(server.computeOnServer(s -> player(s).level().dimension() == Level.OVERWORLD), "should be in the overworld");

			// ---- T60：ON_EMPTY の予告と削除 ----
			waitForMessage(ctx, "鉱山 その1に誰もいなくなりました", 100);
			server.waitFor(s -> state(s).status == WorldStatus.NONE, 20 * 30);
			waitForMessage(ctx, "鉱山 その1を削除しました", 100);

			// ---- T9：資源ワールドにいる状態でワールドを閉じる ----
			clearMessages();
			playerCommand(ctx, "akspareearth enter");
			waitInResource(server);
			// 次の世代では name の名前を引き継がない
			waitForMessage(ctx, "資源ワールド 第 2 世代に入りました", 100);
			check(server.computeOnServer(s -> state(s).customName == null), "customName should be cleared");
		}

		// 開き直すと、入場した場所にいて、通知が出る
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			check(server.computeOnServer(s -> player(s).level().dimension() == Level.OVERWORLD),
					"should be in the overworld after reopening");
			checkNear(position(server), ENTRY, 0.1, "position after reopening");
			waitForMessage(ctx, "ログアウトしたため", 100);
		}
	}
}
