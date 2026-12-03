package com.akf.sparearth.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.akf.sparearth.gametest.TestSupport.*;

/**
 * 出現位置をずらす（spawnSpreadRadius）。
 * 基本設計 T68・T69、詳細設計 D63。
 */
public class SpawnSpreadGameTest implements FabricClientGameTest {
	private static final int RADIUS = 200;
	/** ずらした点から、バニラの安全地点探し（ゲームルール respawnRadius）がさらに動かす分のゆとり。 */
	private static final int SLACK = 48;
	private static final int ENTRIES = 3;

	@Override
	public void runTest(ClientGameTestContext ctx) {
		listenMessages(ctx);
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			server.runCommand("gamemode creative " + PLAYER);
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "stayLimitMinutes", 0, "spawnSpreadRadius", RADIUS));

			List<Vec3> positions = new ArrayList<>();
			BlockPos portal = null;
			boolean hintShown = false;
			for (int i = 0; i < ENTRIES; i++) {
				clearMessages();
				playerCommand(ctx, "akspareearth enter");
				waitInResource(server);
				ctx.waitTicks(20);  // メッセージがクライアントに届くまで
				positions.add(position(server));
				hintShown |= hasMessage("帰還用ポータル（");
				BlockPos current = server.computeOnServer(s -> state(s).returnPortal);
				check(current != null, "return portal should be recorded");
				if (portal == null) {
					portal = current;
				}
				check(portal.equals(current), "return portal should be built only once");
				check(server.computeOnServer(s -> state(s).spawnPos).equals(portal), "spawnPos should be the portal");
				playerCommand(ctx, "akspareearth leave");
				waitOutside(server, 200);
			}

			Vec3 center = Vec3.atBottomCenterOf(portal);
			boolean spread = false;
			for (Vec3 pos : positions) {
				double horizontal = Math.hypot(pos.x - center.x, pos.z - center.z);
				check(horizontal <= RADIUS + SLACK, "spawn should be within the radius: " + pos + " / portal " + center);
				spread |= horizontal > 3;
			}
			check(spread, "at least one spawn should be away from the portal: " + positions);
			check(hintShown, "the return portal position should be shown");
		}
	}
}
