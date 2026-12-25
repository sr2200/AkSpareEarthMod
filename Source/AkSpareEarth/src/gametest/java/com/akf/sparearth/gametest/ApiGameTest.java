package com.akf.sparearth.gametest;

import com.akf.sparearth.api.ResourceEntryResult;
import com.akf.sparearth.api.ResourceLeaveReason;
import com.akf.sparearth.api.ResourceWorldInfo;
import com.akf.sparearth.api.ResourceWorldKind;
import com.akf.sparearth.api.SpareEarthApi;
import com.akf.sparearth.api.SpareEarthEvents;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;

import static com.akf.sparearth.gametest.TestSupport.*;

/**
 * 公開 API・世代ごとの寿命・滞在時間の持ち越し（基本設計 7.2・8.6、詳細設計 16章）。
 * 1 分の制限を実時間で待つところがあるので、1 分半ほどかかる。
 */
public class ApiGameTest implements FabricClientGameTest {
	private static final ResourceWorldKind KIND = ResourceWorldKind.OVERWORLD;
	private static final List<String> EVENTS = new CopyOnWriteArrayList<>();

	@Override
	public void runTest(ClientGameTestContext ctx) {
		listenMessages(ctx);
		SpareEarthEvents.GENERATION_CREATED.register((server, world, level) -> EVENTS.add("created " + world.generation()));
		SpareEarthEvents.GENERATION_DELETED.register((server, world) -> EVENTS.add("deleted " + world.generation()));
		SpareEarthEvents.PLAYER_ENTERED.register((player, world) -> EVENTS.add("entered " + world.generation()));
		SpareEarthEvents.PLAYER_LEFT.register((player, world, reason) -> EVENTS.add("left " + world.generation() + " " + reason));
		SpareEarthEvents.PLAYER_LEFT.register((player, world, reason) -> {
			throw new IllegalStateException("a broken listener must not stop the transfer (expected in this test)");
		});

		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			sp.getConnection().waitForChunksRender();
			server.runCommand("gamemode creative " + PLAYER);
			writeConfig(server, Map.of("deletionTiming", "ON_EMPTY", "emptyGraceSeconds", 0, "stayLimitMinutes", 1,
					"stayRecoveryPercent", 0));
			EVENTS.clear();

			// ---- 世代が無い時 ----
			check(info(server).state() == ResourceWorldInfo.State.NONE, "no generation yet");
			check(!server.computeOnServer(s -> SpareEarthApi.extendLife(s, KIND, Duration.ofHours(1))), "extendLife without a generation");
			check(!server.computeOnServer(s -> SpareEarthApi.extendStay(player(s), KIND, Duration.ofMinutes(1))), "extendStay without a generation");

			// ---- API で入る（滞在時間を 1 分足す）。結果は入り終わってから届く ----
			check(enter(ctx, server, Duration.ofMinutes(1)) == ResourceEntryResult.ENTERED, "enter by the API");
			check(server.computeOnServer(TestSupport::inResource), "inside after ENTERED");
			check(EVENTS.equals(List.of("created 1", "entered 1")), "events after entering: " + EVENTS);
			long left = stay(server);
			check(left > 100_000 && left <= 120_000, "1 minute + 1 extra minute: " + left);
			check(enter(ctx, server, Duration.ZERO) == ResourceEntryResult.ALREADY_INSIDE, "already inside");

			// ---- 寿命を決めると、ON_EMPTY（猶予 0 秒）でも残る ----
			check(server.computeOnServer(s -> SpareEarthApi.extendLife(s, KIND, Duration.ofHours(1))), "extendLife");
			long life = info(server).expiresAt() - System.currentTimeMillis();
			check(life > 3_500_000 && life <= 3_600_000, "expires in an hour: " + life);
			check(server.computeOnServer(s -> SpareEarthApi.leave(player(s))), "leave by the API");
			waitOutside(server, 200);
			ctx.waitTicks(60);
			check(info(server).state() == ResourceWorldInfo.State.OPEN, "the generation stays while its life is set: " + info(server));
			check(EVENTS.contains("left 1 OTHER"), "left event: " + EVENTS);

			// ---- 使った滞在時間を持ち越す。コマンドで縮めると入れなくなり、延ばすとまた入れる ----
			long kept = stay(server);
			check(kept < left, "the used time is carried over: " + kept + " / " + left);
			ctx.waitTicks(40);
			check(stay(server) == kept, "no recovery at 0 %");
			server.runCommand("akspareearth stay " + PLAYER + " -2");
			clearMessages();
			check(enter(ctx, server, Duration.ZERO) == ResourceEntryResult.STAY_USED_UP, "no stay time left");
			waitForMessage(ctx, "次の世代まで入れません", 100);
			server.runCommand("akspareearth stay " + PLAYER + " 1");
			check(enter(ctx, server, Duration.ZERO) == ResourceEntryResult.ENTERED, "enter again after extending");
			check(info(server).generation() == 1, "still generation 1");

			// ---- 時間切れ ----
			waitOutside(server, 20 * 80);
			check(EVENTS.contains("left 1 TIME_LIMIT"), "time limit event: " + EVENTS);

			// ---- 設定どおりに戻すと ON_EMPTY で消え、次の世代では滞在時間が元に戻る ----
			server.runCommand("akspareearth lifetime default");
			server.waitFor(s -> SpareEarthApi.info(s, KIND).orElseThrow().state() == ResourceWorldInfo.State.NONE, 400);
			check(EVENTS.contains("deleted 1"), "deleted event: " + EVENTS);
			check(enter(ctx, server, Duration.ZERO) == ResourceEntryResult.ENTERED, "enter the next generation");
			check(info(server).generation() == 2, "generation 2");
			check(stay(server) > 50_000, "a full stay in the new generation: " + stay(server));

			// ---- コマンドで寿命を決める。予告（300 秒前）の範囲なら、すぐ入れなくなる ----
			server.runCommand("akspareearth lifetime 3");
			server.waitFor(s -> SpareEarthApi.info(s, KIND).orElseThrow().state() == ResourceWorldInfo.State.CLOSING, 100);
			server.runCommand("akspareearth reset");
			server.waitFor(s -> EVENTS.contains("left 2 WORLD_RESET") && EVENTS.contains("deleted 2"), 400);
		}
	}

	private static ResourceWorldInfo info(TestServerContext server) {
		return server.computeOnServer(s -> SpareEarthApi.info(s, KIND).orElseThrow());
	}

	private static long stay(TestServerContext server) {
		return server.computeOnServer(s -> SpareEarthApi.remainingStay(player(s), KIND).orElseThrow().toMillis());
	}

	private static ResourceEntryResult enter(ClientGameTestContext ctx, TestServerContext server, Duration extra) {
		CompletableFuture<ResourceEntryResult> done = server.computeOnServer(s -> SpareEarthApi.enter(player(s), KIND, extra));
		server.waitFor(s -> done.isDone(), CREATE_TIMEOUT);
		ctx.waitTicks(10);
		return done.join();
	}
}
