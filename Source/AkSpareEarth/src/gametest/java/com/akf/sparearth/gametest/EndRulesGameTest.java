package com.akf.sparearth.gametest;

import com.akf.sparearth.world.ResourceDimension;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.end.EnderDragonFight;

import java.util.Map;

import static com.akf.sparearth.gametest.TestSupport.*;

/** 資源ワールドのエンドポータルと、現世のエンドのドラゴンの戦い。基本設計 T54、詳細設計 D74。 */
public class EndRulesGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext ctx) {
		listenMessages(ctx);
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			server.runCommand("gamemode creative " + PLAYER);

			// ---- T54：allowPortals = false なら、資源ワールドのエンドポータルに入っても移動しない ----
			writeConfig(server, allManual());
			enterDimension(ctx, server, ResourceDimension.OVERWORLD);
			BlockPos portal = server.computeOnServer(s -> state(s).returnPortal).offset(0, 20, 20);
			server.runCommand(setblock(ResourceDimension.OVERWORLD.key(), portal, "end_portal"));
			server.runCommand(setblock(ResourceDimension.OVERWORLD.key(), portal.below(), "stone"));
			server.runOnServer(s -> player(s).setPortalCooldown(0));
			stepInto(server, ResourceDimension.OVERWORLD.key(), portal);
			ctx.waitTicks(100);
			check(server.computeOnServer(s -> player(s).level().dimension() == ResourceDimension.OVERWORLD.key()
					&& player(s).blockPosition().equals(portal)), "the end portal should not work in the resource world");
			// 同じポータルが、true なら働く（上の確認が空振りでないこと）。中に立ったままだとクールダウンが切れない（バニラ）ので、切っておく
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "endDeletionTiming", "MANUAL", "allowPortals", true));
			server.runOnServer(s -> player(s).setPortalCooldown(0));
			server.waitFor(s -> player(s).level().dimension() == Level.END, 400);

			// ---- D74：現世のエンドのドラゴンの戦いは、資源エンドに出入りしても変わらない ----
			writeConfig(server, allManual());
			server.waitFor(s -> s.getLevel(Level.END).getDragons().size() == 1, 20 * 60);
			ctx.waitTicks(40);
			visitResourceEnd(ctx, server, 0);
			check(server.computeOnServer(s -> s.getLevel(Level.END).getDragons().size()) == 1, "the dragon should still be alive");

			server.runCommand("execute in minecraft:the_end run kill @e[type=minecraft:ender_dragon]");
			server.waitFor(s -> s.getLevel(Level.END).getDragonFight().hasPreviouslyKilledDragon(), 20 * 30);
			ctx.waitTicks(40);
			visitResourceEnd(ctx, server, 1);
			check(server.computeOnServer(s -> s.getLevel(Level.END).getDragons().isEmpty()), "the dragon should stay dead");
		}
	}

	private static void visitResourceEnd(ClientGameTestContext ctx, TestServerContext server, int gateways) {
		String before = fight(server);
		check(server.computeOnServer(EndRulesGameTest::gateways) == gateways, "end gateways before the visit: " + before);
		enterDimension(ctx, server, ResourceDimension.END);
		ctx.waitTicks(100);
		playerCommand(ctx, "akspareearth leave");
		server.waitFor(s -> player(s).level().dimension() == Level.END, 200);
		ctx.waitTicks(40);
		check(before.equals(fight(server)), "the dragon fight changed: " + before + " -> " + fight(server));
	}

	private static JsonElement encodeFight(MinecraftServer server) {
		return EnderDragonFight.CODEC.encodeStart(server.registryAccess().createSerializationContext(JsonOps.INSTANCE),
				server.getLevel(Level.END).getDragonFight()).getOrThrow();
	}

	private static String fight(TestServerContext server) {
		return server.computeOnServer(s -> encodeFight(s).toString());
	}

	/** 開いたエンドゲートウェイの数（20 個から、まだ開いていない番号の数を引く）。 */
	private static int gateways(MinecraftServer server) {
		return 20 - encodeFight(server).getAsJsonObject().getAsJsonArray("gateways").size();
	}
}
