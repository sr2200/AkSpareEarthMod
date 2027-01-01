package com.akf.sparearth.gametest;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.world.ResourceDimension;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.Map;

import static com.akf.sparearth.gametest.TestSupport.*;

/**
 * ポータルの細かい決まり（大きい枠・普通のネザーポータル・乗り物・ピストン・作り直し・ログアウト・ネザーからの入場）。
 * 基本設計 T41・T42・T43（ピストン）・T44・T48・T49、詳細設計 D46〜D53（D48 はウィザーの代わりに同じ処理を直接呼ぶ）。
 */
public class PortalRulesGameTest implements FabricClientGameTest {
	private static final BlockPos BIG = new BlockPos(11, 101, 5);
	private static final BlockPos OBSIDIAN = new BlockPos(21, 101, 5);
	private static final BlockPos NETHER_FRAME = new BlockPos(1, 91, 1);

	@Override
	public void runTest(ClientGameTestContext ctx) {
		listenMessages(ctx);
		TestWorldSave save;
		BlockPos kept;
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			server.runCommand("gamemode creative " + PLAYER);
			writeConfig(server, Map.of("deletionTiming", "MANUAL"));

			// ---- T42：内側 3×4 の枠でも入れる ----
			lightFrame(server, Level.OVERWORLD, BIG, 3, 4, "netherite_block", "diamond_block");
			ctx.waitTicks(2);
			check(isPortal(server, Level.OVERWORLD, BIG) && isPortal(server, Level.OVERWORLD, BIG.offset(2, 3, 0)),
					"a larger frame should become a portal");

			// ---- D47：トロッコに乗ったまま入ると、プレイヤーだけ入る ----
			server.runCommand("fill 11 100 6 13 100 8 minecraft:stone");
			teleport(server, Level.OVERWORLD, 12.5, 101, 7.5);
			ctx.waitTicks(5);
			server.runOnServer(s -> {
				Entity cart = EntityTypes.MINECART.create(s.overworld(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				cart.setPos(12.5, 101, 7.5);
				s.overworld().addFreshEntity(cart);
				check(player(s).startRiding(cart, true, true), "the player should ride the minecart");
			});
			ctx.waitTicks(5);
			server.runOnServer(s -> player(s).getVehicle().teleportTo(BIG.getX() + 1.5, BIG.getY(), BIG.getZ() + 0.5));
			waitInResource(server);
			check(server.computeOnServer(s -> player(s).getVehicle() == null), "the player should leave the minecart");
			check(server.computeOnServer(s -> s.overworld().getEntities(EntityTypes.MINECART, new AABB(BIG).inflate(8), e -> true).size()) == 1,
					"the minecart should stay in the overworld");

			// ---- D46：帰還用ポータルの中にいる間はクールダウンが続き、出ると減る ----
			ctx.waitTicks(20 * 16);
			check(server.computeOnServer(s -> inResource(s) && player(s).getPortalCooldown() > 0), "the cooldown should continue in the portal");
			BlockPos portal = server.computeOnServer(s -> state(s).returnPortal);
			int before = server.computeOnServer(s -> player(s).getPortalCooldown());
			teleport(server, ModConstants.RESOURCE_LEVEL, portal.getX() + 0.5, portal.getY(), portal.getZ() + 1.5);
			ctx.waitTicks(40);
			check(server.computeOnServer(s -> player(s).getPortalCooldown()) < before, "the cooldown should decrease outside the portal");

			// ---- T43（ピストン）・D48：押しても、ブロックを壊す処理（ウィザーなど）を呼んでも変わらない ----
			BlockPos side = portal.west().above();
			server.runCommand(setblock(ModConstants.RESOURCE_LEVEL, side.west(), "piston[facing=east]"));
			server.runCommand(setblock(ModConstants.RESOURCE_LEVEL, side.west(2), "redstone_block"));
			ctx.waitTicks(20);
			check(intact(server), "a piston should not move the return portal");
			check(!server.computeOnServer(s -> resource(s).destroyBlock(side, true)), "destroyBlock should be refused");
			check(!server.computeOnServer(s -> resource(s).removeBlock(portal, false)), "removeBlock should be refused");
			check(intact(server), "the return portal should remain");

			// ---- T48：reset のあとに入ると、新しい世代にも帰還用ポータルがある ----
			server.runCommand("akspareearth reset");
			waitOutside(server, 200);
			waitDeleted(server, ResourceDimension.OVERWORLD);
			teleport(server, Level.OVERWORLD, 12.5, 101, 7.5);
			ctx.waitTicks(20 * 16);
			stepInto(server, Level.OVERWORLD, BIG);
			waitInResource(server);
			check(server.computeOnServer(s -> state(s).generation == 2) && intact(server), "the new generation should have a return portal");

			// ---- D52：管理者は /setblock で消せる ----
			kept = server.computeOnServer(s -> state(s).returnPortal);
			server.runCommand(setblock(ModConstants.RESOURCE_LEVEL, kept.west(), "air"));
			ctx.waitTicks(5);
			check(server.computeOnServer(s -> resource(s).getBlockState(kept.west()).isAir()), "setblock should remove the frame");

			// ---- D50・D51：帰還用ポータルの記録が無い世代に入ると作られる。空中でも足場が置かれる ----
			playerCommand(ctx, "akspareearth leave");
			waitOutside(server, 200);
			BlockPos inAir = new BlockPos(kept.getX() + 40, 250, kept.getZ());
			server.runOnServer(s -> {
				state(s).returnPortal = null;
				state(s).spawnPos = inAir;
				state(s).setDirty();
			});
			playerCommand(ctx, "akspareearth enter");
			waitInResource(server);
			check(server.computeOnServer(s -> inAir.equals(state(s).returnPortal)) && intact(server), "the return portal should be rebuilt");
			check(server.computeOnServer(s -> !resource(s).getBlockState(inAir.offset(0, -1, 1)).isAir()
					&& !resource(s).getBlockState(inAir.offset(0, -1, -1)).isAir()), "there should be a floor on both sides");
			playerCommand(ctx, "akspareearth leave");
			waitOutside(server, 200);

			// ---- T41：黒曜石だけのネザーポータルはバニラのまま ----
			lightFrame(server, Level.OVERWORLD, OBSIDIAN, 2, 3, "obsidian", "obsidian");
			teleport(server, Level.OVERWORLD, OBSIDIAN.getX() + 0.5, 120, 20.5);
			server.runOnServer(s -> player(s).setPortalCooldown(0));
			stepInto(server, Level.OVERWORLD, OBSIDIAN);
			server.waitFor(s -> player(s).level().dimension() == Level.NETHER, 20 * 60);

			// ---- D53：ネザーに作った枠から入ると、ネザーのその枠へ戻る ----
			teleport(server, Level.NETHER, 1.5, 120, 20.5);
			ctx.waitTicks(20);
			server.runCommand("execute in minecraft:the_nether run fill -2 89 -2 5 96 4 minecraft:air");
			lightFrame(server, Level.NETHER, NETHER_FRAME, 2, 3, "netherite_block", "diamond_block");
			ctx.waitTicks(2);
			check(isPortal(server, Level.NETHER, NETHER_FRAME), "the frame should become a portal in the nether");
			server.runOnServer(s -> player(s).setPortalCooldown(0));
			stepInto(server, Level.NETHER, NETHER_FRAME);
			waitInResource(server);
			playerCommand(ctx, "akspareearth leave");
			waitOutside(server, 200);
			check(server.computeOnServer(s -> player(s).level().dimension() == Level.NETHER
					&& player(s).blockPosition().equals(NETHER_FRAME)), "should return into the nether portal");

			// ---- T44：枠を壊すとポータルが消える ----
			server.runCommand(setblock(Level.NETHER, NETHER_FRAME.west(), "air"));
			ctx.waitTicks(5);
			check(!isPortal(server, Level.NETHER, NETHER_FRAME), "the portal should vanish with its frame");

			// ---- T49：ポータルで入って、中でワールドを閉じる ----
			teleport(server, Level.OVERWORLD, 12.5, 101, 7.5);
			ctx.waitTicks(20);
			server.runOnServer(s -> player(s).setPortalCooldown(0));
			stepInto(server, Level.OVERWORLD, BIG);
			waitInResource(server);
		}

		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			check(server.computeOnServer(s -> player(s).blockPosition().equals(BIG)), "should be back in the entry portal: " + position(server));
			ctx.waitTicks(100);
			check(server.computeOnServer(s -> !inResource(s)), "should not enter again until leaving the portal");
			// ---- D49：開き直したあとも壊せない ----
			check(!server.computeOnServer(s -> {
				BlockPos p = state(s).returnPortal;
				resource(s).getChunk(p);
				return resource(s).destroyBlock(p.west(), true);
			}), "the return portal should stay protected after reopening");
		}
	}

	private static ServerLevel resource(MinecraftServer server) {
		return manager(server, ResourceDimension.OVERWORLD).level();
	}

	/** 帰還用ポータルの枠とポータルブロックがそろっているか。 */
	private static boolean intact(TestServerContext server) {
		return server.computeOnServer(s -> {
			BlockPos p = state(s).returnPortal;
			for (int j = 0; j < 3; j++) {
				if (!resource(s).getBlockState(p.offset(-1, j, 0)).is(Blocks.DIAMOND_BLOCK)
						|| !resource(s).getBlockState(p.offset(2, j, 0)).is(Blocks.DIAMOND_BLOCK)
						|| !resource(s).getBlockState(p.offset(0, j, 0)).is(Blocks.NETHER_PORTAL)) {
					return false;
				}
			}
			return resource(s).getBlockState(p.below()).is(Blocks.NETHERITE_BLOCK);
		});
	}
}
