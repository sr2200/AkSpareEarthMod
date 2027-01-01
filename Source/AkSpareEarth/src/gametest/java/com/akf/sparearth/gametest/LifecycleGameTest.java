package com.akf.sparearth.gametest;

import com.akf.sparearth.data.ResourceWorldState;
import com.akf.sparearth.data.WorldStatus;
import com.akf.sparearth.world.ResourceDimension;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.storage.LevelData;

import java.lang.reflect.Field;
import java.util.Map;

import static com.akf.sparearth.gametest.TestSupport.*;

/**
 * 世代の寿命・名前・死亡と、ワールドを開き直したときの引き継ぎ。
 * 基本設計 T32（DAILY）・T61・T62・T64・T72・T85、詳細設計 D59〜D61・D65・D71・D78。
 */
public class LifecycleGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext ctx) {
		listenMessages(ctx);
		TestWorldSave save;
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			server.runCommand("gamemode creative " + PLAYER);

			// ---- D60：猶予 0 秒なら、予告なしですぐ消える ----
			writeConfig(server, Map.of("deletionTiming", "ON_EMPTY", "emptyGraceSeconds", 0));
			enter(ctx, server);
			leave(ctx, server);
			waitDeleted(server, ResourceDimension.OVERWORLD);
			check(!hasMessage("誰もいなくなりました"), "there should be no warning without a grace period");

			// ---- T61：死んでリスポーンすると予告が出る。猶予の間に入り直すと、落とした物が残っている ----
			writeConfig(server, Map.of("deletionTiming", "ON_EMPTY", "emptyGraceSeconds", 30));
			enter(ctx, server);
			long generation = server.computeOnServer(s -> state(s).generation);
			server.runCommand("give " + PLAYER + " minecraft:diamond 3");
			dieAndRespawn(ctx, server);
			waitForMessage(ctx, "に誰もいなくなりました", 100);
			enter(ctx, server);
			check(server.computeOnServer(s -> state(s).generation) == generation, "should be the same generation");
			server.waitFor(s -> player(s).level().getEntities(EntityTypes.ITEM, player(s).getBoundingBox().inflate(16),
					e -> true).size() > 0 || player(s).getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) == 3, 200);

			// ---- T62：猶予が過ぎてから入ると、新しい世代になっている ----
			writeConfig(server, Map.of("deletionTiming", "ON_EMPTY", "emptyGraceSeconds", 2));
			dieAndRespawn(ctx, server);
			waitDeleted(server, ResourceDimension.OVERWORLD);
			enter(ctx, server);
			check(server.computeOnServer(s -> state(s).generation) == generation + 1, "should be a new generation");

			// ---- T32（DAILY）：予告中に取り消すと、次の日まで消えない。予告も繰り返さない ----
			String soon = java.time.LocalTime.now().plusMinutes(3).format(com.akf.sparearth.config.SpareEarthConfig.TIME_FORMAT);
			long now = System.currentTimeMillis();
			writeConfig(server, Map.of("deletionTiming", "DAILY", "dailyResetTime", soon, "warningSeconds", 3600));
			server.runOnServer(s -> {
				// 昨日作った世代ではないので、今日のその時刻が予定になる
				check(state(s).deleteAt > now && state(s).deleteAt < now + 4 * 60_000L, "should be planned soon: " + state(s).deleteAt);
			});
			server.waitFor(s -> state(s).status == WorldStatus.PENDING_DELETE, 100);
			server.runCommand("akspareearth reset cancel");
			ctx.waitTicks(60);
			server.runOnServer(s -> {
				check(state(s).status == WorldStatus.ACTIVE, "the cancelled warning should not start again: " + state(s).status);
				check(state(s).deleteAt > now + 12 * 3600_000L, "should be planned for the next day: " + state(s).deleteAt);
			});

			// ---- T64：資源ワールドのリスポーン地点に時間切れで生き返っても、すぐ外へ戻される ----
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "allowSetRespawnInResourceWorld", true, "stayLimitMinutes", 1));
			clearMessages();
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.setRespawnPosition(new ServerPlayer.RespawnConfig(
						LevelData.RespawnData.of(p.level().dimension(), p.blockPosition(), 0, 0), true), false);
			});
			dieInResource(ctx, server);
			server.runOnServer(s -> manager(s, ResourceDimension.OVERWORLD).stayTimer().extend(player(s), -58_000L));
			waitOutside(server, 20 * 80);
			waitRespawnedOnClient(ctx, server);
			server.runOnServer(s -> player(s).setRespawnPosition(null, false));
			server.runCommand("gamemode creative " + PLAYER);

			// ---- T72：名前の書式を変える。付けた名前は引数なしの name で消える ----
			server.runCommand("akspareearth reset");
			waitDeleted(server, ResourceDimension.OVERWORLD);
			writeConfig(server, Map.of("deletionTiming", "MANUAL", "worldName", "採掘場 #{n}", "terrainPreset", "minecraft:amplified"));
			enter(ctx, server);
			String name = "採掘場 #" + server.computeOnServer(s -> state(s).generation);
			waitForMessage(ctx, name + "に入りました", 100);
			playerCommand(ctx, "akspareearth info");
			waitForMessage(ctx, "―― " + name + " ――", 100);
			ctx.waitFor(mc -> bossBars(mc).contains(name), 100);
			playerCommand(ctx, "akspareearth name 鉱山");
			ctx.waitFor(mc -> bossBars(mc).contains("鉱山"), 100);
			clearMessages();
			playerCommand(ctx, "akspareearth name");
			waitForMessage(ctx, name, 100);
			ctx.waitFor(mc -> bossBars(mc).contains(name), 100);

			// 開き直す前の用意：名前を付け、地形の設定を変えておく
			playerCommand(ctx, "akspareearth name 鉱山");
			server.waitFor(s -> "鉱山".equals(state(s).customName), 100);
			writeConfig(server, Map.of("deletionTiming", "MANUAL"));

			// ---- D61：死亡画面のままワールドを閉じる ----
			dieInResource(ctx, server);
		}

		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			check(server.computeOnServer(s -> !inResource(s)), "should be outside after logging out on the death screen");
			if (server.computeOnServer(s -> player(s).isDeadOrDying())) {
				ctx.runOnClient(mc -> mc.player.respawn());
			}
			waitOutside(server, 200);
			server.runCommand("gamemode creative " + PLAYER);

			// ---- T85・D65：開き直しても地形タイプと名前は変わらない ----
			checkTerrain(server, "minecraft:amplified", true);
			check(server.computeOnServer(s -> "鉱山".equals(state(s).customName)), "the name should be kept");
			server.runCommand("akspareearth reset");
			waitDeleted(server, ResourceDimension.OVERWORLD);
			enter(ctx, server);
			check(server.computeOnServer(s -> state(s).customName == null), "the next generation should not keep the name");
			checkTerrain(server, "minecraft:normal", false);
			leave(ctx, server);
			// ---- D71：地形タイプの記録が無い世代（前の版）。設定を変えて開き直しても標準の地形のまま ----
			server.runOnServer(s -> {
				state(s).terrainPreset = null;
				state(s).setDirty();
			});
		}

		writeConfigOffline(Map.of("deletionTiming", "MANUAL", "terrainPreset", "minecraft:amplified"));
		try (TestSingleplayerContext sp = save.open()) {
			sp.getConnection().waitForChunksRender();
			checkTerrain(sp.getServer(), null, false);
		}

		// ---- D59：ON_EMPTY で、残っていた世代を誰も入らずに開くと、予告なしで消える ----
		clearMessages();
		writeConfigOffline(Map.of("deletionTiming", "ON_EMPTY", "emptyGraceSeconds", 3));
		try (TestSingleplayerContext sp = save.open()) {
			sp.getConnection().waitForChunksRender();
			waitDeleted(sp.getServer(), ResourceDimension.OVERWORLD);
			waitForMessage(ctx, "を削除しました", 100);
			check(!hasMessage("誰もいなくなりました"), "there should be no warning when nobody entered");
		}

		// ---- D78：予告を取り消した世代は、reload しても開き直しても、作った時刻から数えた寿命では消えない ----
		Map<String, Object> interval = Map.of("deletionTiming", "INTERVAL", "intervalMinutes", 60, "warningSeconds", 300);
		long generation;
		writeConfigOffline(interval);
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			enter(ctx, server);
			leave(ctx, server);
			generation = server.computeOnServer(s -> state(s).generation);
			ageTo(server, 58);
			writeConfig(server, interval);
			server.waitFor(s -> state(s).status == WorldStatus.PENDING_DELETE, 100);
			server.runCommand("akspareearth reset cancel");
			server.waitFor(s -> state(s).status == WorldStatus.ACTIVE, 100);
			// 取り消したあとに、もとの寿命（60 分）が過ぎた
			ageTo(server, 61);
			writeConfig(server, interval);
			ctx.waitTicks(40);
			checkKept(server, generation, "after reload");
		}
		try (TestSingleplayerContext sp = save.open()) {
			sp.getConnection().waitForChunksRender();
			ctx.waitTicks(40);
			checkKept(sp.getServer(), generation, "after reopening");
		}
	}

	/** 今の世代を、minutes 分前に作ったことにする。 */
	private static void ageTo(TestServerContext server, int minutes) {
		server.runOnServer(s -> {
			state(s).createdAt = System.currentTimeMillis() - minutes * 60_000L;
			state(s).setDirty();
		});
	}

	private static void checkKept(TestServerContext server, long generation, String when) {
		server.runOnServer(s -> {
			check(state(s).status == WorldStatus.ACTIVE && state(s).generation == generation,
					"the cancelled generation should be kept " + when + ": " + state(s).status);
			check(state(s).deleteAt > System.currentTimeMillis() + 50 * 60_000L, "should be counted from the cancel " + when);
		});
	}

	private static void enter(ClientGameTestContext ctx, TestServerContext server) {
		clearMessages();
		playerCommand(ctx, "akspareearth enter");
		waitInResource(server);
		ctx.waitTicks(20);
	}

	private static void leave(ClientGameTestContext ctx, TestServerContext server) {
		playerCommand(ctx, "akspareearth leave");
		waitOutside(server, 200);
	}

	private static void dieAndRespawn(ClientGameTestContext ctx, TestServerContext server) {
		dieInResource(ctx, server);
		ctx.runOnClient(mc -> mc.player.respawn());
		waitOutside(server, 200);
		waitRespawnedOnClient(ctx, server);
	}

	private static String bossBars(net.minecraft.client.Minecraft mc) {
		try {
			Field events = BossHealthOverlay.class.getDeclaredField("events");
			events.setAccessible(true);
			StringBuilder text = new StringBuilder();
			for (Object bar : ((Map<?, ?>) events.get(mc.gui.hud.getBossOverlay())).values()) {
				text.append(((BossEvent) bar).getName().getString()).append('\n');
			}
			return text.toString();
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static void checkTerrain(TestServerContext server, String preset, boolean amplified) {
		server.runOnServer(s -> {
			ResourceWorldState state = state(s);
			check(java.util.Objects.equals(preset, state.terrainPreset), "terrainPreset should be " + preset + ": " + state.terrainPreset);
			check(manager(s, ResourceDimension.OVERWORLD).level().getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator g
					&& g.generatorSettings().is(amplified ? NoiseGeneratorSettings.AMPLIFIED : NoiseGeneratorSettings.OVERWORLD),
					"the generator should be " + (amplified ? "amplified" : "normal"));
		});
	}
}
