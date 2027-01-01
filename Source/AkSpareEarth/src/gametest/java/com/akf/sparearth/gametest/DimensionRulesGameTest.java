package com.akf.sparearth.gametest;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.world.ResourceDimension;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;

import static com.akf.sparearth.gametest.TestSupport.*;

/**
 * ワールドボーダーと出現位置、資源ネザー・資源エンドの地形、次元をまたぐエンダーパール。
 * 基本設計 T70・T92、詳細設計 D67・D69・D73・D75・D76。
 */
public class DimensionRulesGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext ctx) {
		listenMessages(ctx);
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			server.runCommand("gamemode creative " + PLAYER);
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "netherDeletionTiming", "MANUAL", "endDeletionTiming", "MANUAL",
					"worldBorderDiameter", 1000, "spawnSpreadRadius", 5000, "endWorldBorderDiameter", 4000, "endSpawnSpreadRadius", 500));

			// ---- T70：ずらす距離が大きくても、ワールドボーダーのそばや外には出ない ----
			for (int i = 0; i < 3; i++) {
				enter(ctx, server, ResourceDimension.OVERWORLD);
				Vec3 pos = position(server);
				check(Math.abs(pos.x) < 500 && Math.abs(pos.z) < 500, "should appear inside the world border: " + pos);
				leave(ctx, server);
			}

			// ---- D69：投げたパールが着く前に別の資源の次元へ移っても、引き戻されない ----
			enter(ctx, server, ResourceDimension.OVERWORLD);
			server.runOnServer(s -> {
				ServerLevel level = (ServerLevel) player(s).level();
				ThrownEnderpearl pearl = new ThrownEnderpearl(level, player(s), new ItemStack(Items.ENDER_PEARL));
				pearl.setPos(player(s).getX() + 4, level.getMaxY() + 400, player(s).getZ());
				level.addFreshEntity(pearl);
				player(s).registerEnderPearl(pearl);
			});
			leave(ctx, server);
			enter(ctx, server, ResourceDimension.NETHER);
			waitForMessage(ctx, "エンダーパールでは", 20 * 60);
			check(server.computeOnServer(s -> player(s).level().dimension() == ModConstants.RESOURCE_NETHER), "should stay in the resource nether");
			leave(ctx, server);

			// ---- D67：シード値を変えても、資源ネザーの帰還用ポータルは溶岩の海より上の空いた所にできる ----
			for (long seed = 1; seed <= 3; seed++) {
				recreate(server, ResourceDimension.NETHER, seed);
				enter(ctx, server, ResourceDimension.NETHER);
				ctx.waitTicks(60);
				server.runOnServer(s -> {
					ServerLevel level = manager(s, ResourceDimension.NETHER).level();
					BlockPos p = manager(s, ResourceDimension.NETHER).state().returnPortal;
					check(p.getY() > level.getSeaLevel(), "should be above the lava sea: " + p);
					for (BlockPos q : BlockPos.betweenClosed(p.offset(-2, 0, -1), p.offset(3, 3, 1))) {
						check(level.getFluidState(q).isEmpty(), "lava should not flow into the portal: " + q);
					}
				});
				leave(ctx, server);
			}

			// ---- D75・D76：資源エンドの出現位置はワールドボーダーの中で、足元がある ----
			for (long seed = 1; seed <= 2; seed++) {
				recreate(server, ResourceDimension.END, seed);
				for (int i = 0; i < 2; i++) {
					enter(ctx, server, ResourceDimension.END);
					server.runOnServer(s -> {
						BlockPos feet = player(s).blockPosition();
						BlockPos p = manager(s, ResourceDimension.END).state().returnPortal;
						check(Math.abs(p.getX()) < 2000 && Math.abs(p.getZ()) < 2000, "the portal should be inside the border: " + p);
						check(Math.abs(feet.getX()) < 2000 && Math.abs(feet.getZ()) < 2000, "should be inside the border: " + feet);
						check(!player(s).level().getBlockState(feet.below()).isAir(), "should not appear above the void: " + feet);
					});
					leave(ctx, server);
				}
			}

			// ---- T92：中央の島に黒曜石の柱はあるが、ドラゴンと帰還用のエンドポータルは無い ----
			server.runOnServer(s -> {
				ServerLevel level = manager(s, ResourceDimension.END).level();
				boolean spike = false;
				for (int cx = -4; cx <= 4; cx++) {
					for (int cz = -4; cz <= 4; cz++) {
						level.getChunk(cx, cz);
					}
				}
				for (int x = -60; x <= 60; x++) {
					for (int z = -60; z <= 60; z++) {
						int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
						for (int d = 1; d <= 4 && y - d > level.getMinY(); d++) {
							var block = level.getBlockState(new BlockPos(x, y - d, z));
							spike |= block.is(Blocks.OBSIDIAN);
							check(!block.is(Blocks.END_PORTAL), "there should be no end portal at " + x + ", " + z);
						}
					}
				}
				check(spike, "there should be obsidian pillars");
				check(level.getDragons().isEmpty() && level.getDragonFight() == null, "there should be no dragon");
				// ---- D73：ドラゴンの戦いの保存データができない ----
				s.saveEverything(true, true, true);
			});
			ctx.waitTicks(40);
			Path folder = server.computeOnServer(s -> manager(s, ResourceDimension.END).directory());
			try (Stream<Path> files = Files.walk(folder)) {
				check(files.noneMatch(f -> f.getFileName().toString().contains("dragon")), "there should be no dragon fight data");
			} catch (IOException e) {
				throw new AssertionError("Could not list " + folder, e);
			}
		}
	}

	private static String argument(ResourceDimension dimension) {
		return dimension == ResourceDimension.OVERWORLD ? "" : " " + dimension.commandName();
	}

	private static void enter(ClientGameTestContext ctx, TestServerContext server, ResourceDimension dimension) {
		playerCommand(ctx, "akspareearth enter" + argument(dimension));
		server.waitFor(s -> player(s).level().dimension() == dimension.key(), CREATE_TIMEOUT);
		ctx.waitTicks(10);
	}

	private static void leave(ClientGameTestContext ctx, TestServerContext server) {
		playerCommand(ctx, "akspareearth leave");
		waitOutside(server, 200);
		check(server.computeOnServer(s -> player(s).level().dimension() == Level.OVERWORLD), "should return to the overworld");
	}

	private static void recreate(TestServerContext server, ResourceDimension dimension, long seed) {
		server.runCommand("akspareearth reset" + argument(dimension) + " " + seed);
		waitDeleted(server, dimension);
	}
}
