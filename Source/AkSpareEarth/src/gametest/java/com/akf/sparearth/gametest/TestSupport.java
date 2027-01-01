package com.akf.sparearth.gametest;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.config.SpareEarthConfig;
import com.akf.sparearth.data.ResourceWorldState;
import com.akf.sparearth.data.WorldStatus;
import com.akf.sparearth.world.ResourceDimension;
import com.akf.sparearth.world.ResourceWorldManager;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** クライアント GameTest の共通処理（詳細設計 15章）。 */
final class TestSupport {
	/** 開発用クライアントのプレイヤー名（Loom の既定値）。 */
	static final String PLAYER = "Player0";
	/** 資源ワールドの生成と出現位置探しを待つ最大 tick。 */
	static final int CREATE_TIMEOUT = 20 * 120;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final List<String> MESSAGES = new ArrayList<>();
	private static boolean listening;

	private TestSupport() {
	}

	// ---- チャット ----

	/**
	 * クライアントの言語を日本語にして、受け取ったシステムメッセージを記録し始める。何回呼んでもよい。
	 * テストは日本語の文で確かめる。開発用クライアントの既定の言語は英語なので、言語ファイル（en_us.json）の訳が出てしまうため。
	 */
	static synchronized void listenMessages(ClientGameTestContext ctx) {
		useLanguage(ctx, "ja_jp");
		if (!listening) {
			listening = true;
			ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
				synchronized (MESSAGES) {
					MESSAGES.add(message.getString());
				}
			});
		}
		clearMessages();
	}

	/** クライアントの言語を変える（すでにその言語なら何もしない）。本 Mod の言語ファイルが読めることも確かめる。 */
	static void useLanguage(ClientGameTestContext ctx, String code) {
		CompletableFuture<Void> reload = ctx.computeOnClient(mc -> {
			if (code.equals(mc.getLanguageManager().getSelected())) {
				return CompletableFuture.completedFuture(null);
			}
			mc.getLanguageManager().setSelected(code);
			mc.options.languageCode = code;
			return mc.reloadResourcePacks();
		});
		ctx.waitFor(mc -> reload.isDone(), 20 * 60);
		ctx.waitTicks(20);  // 読み込み中の画面が消えるのを待つ
		String key = "message.ak_spare_earth.preparing";
		check(ctx.computeOnClient(mc -> Language.getInstance().has(key)), "the language file should be loaded: " + key);
	}

	static void clearMessages() {
		synchronized (MESSAGES) {
			MESSAGES.clear();
		}
	}

	static boolean hasMessage(String part) {
		synchronized (MESSAGES) {
			return MESSAGES.stream().anyMatch(m -> m.contains(part));
		}
	}

	/** 記録したメッセージのうち、日本語の文字が入っているもの。 */
	static List<String> japaneseMessages() {
		synchronized (MESSAGES) {
			return MESSAGES.stream().filter(m -> m.codePoints().anyMatch(c -> c >= 0x3040 && c <= 0x9FFF)).toList();
		}
	}

	static void waitForMessage(ClientGameTestContext ctx, String part, int timeout) {
		ctx.waitFor(mc -> hasMessage(part), timeout);
	}

	// ---- 設定 ----

	/** writeConfig と同じ設定を、サーバーを動かさずに読み込ませる（ワールドを開き直す前に使う）。 */
	static void writeConfigOffline(Map<String, Object> overrides) {
		writeConfigFile(overrides);
		check(ConfigManager.load(), "the config should be readable");
	}

	/**
	 * デフォルト値に overrides を上書きした設定ファイルを書き、/akspareearth reload で読み直す。
	 * 前のテストの設定は残らない。世代のテーマは、overrides に無ければ付けない。
	 */
	static void writeConfig(TestServerContext server, Map<String, Object> overrides) {
		writeConfigFile(overrides);
		server.runCommand("akspareearth reload");
	}

	private static void writeConfigFile(Map<String, Object> overrides) {
		JsonObject json = GSON.toJsonTree(new SpareEarthConfig()).getAsJsonObject();
		json.addProperty("themeChancePercent", 0);  // テーマは確率で決まるので、確かめるテストだけが付ける
		for (Map.Entry<String, Object> e : overrides.entrySet()) {
			if (!json.has(e.getKey())) {
				throw new AssertionError("Unknown config key: " + e.getKey());
			}
			JsonElement value = GSON.toJsonTree(e.getValue());
			json.add(e.getKey(), value);
		}
		try {
			Files.createDirectories(ConfigManager.path().getParent());
			Files.writeString(ConfigManager.path(), GSON.toJson(json), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new AssertionError("Could not write the config", e);
		}
	}

	// ---- プレイヤー ----

	/** プレイヤーとしてコマンドを送る（先頭の / は付けない）。 */
	static void playerCommand(ClientGameTestContext ctx, String command) {
		ctx.runOnClient(mc -> mc.player.connection.sendCommand(command));
	}

	static ServerPlayer player(MinecraftServer server) {
		ServerPlayer player = server.getPlayerList().getPlayerByName(PLAYER);
		if (player == null) {
			throw new AssertionError(PLAYER + " is not online");
		}
		return player;
	}

	static boolean inResource(MinecraftServer server) {
		ServerPlayer player = server.getPlayerList().getPlayerByName(PLAYER);
		return player != null && ModConstants.isResourceLevel(player.level());
	}

	static boolean outsideAndAlive(MinecraftServer server) {
		ServerPlayer player = server.getPlayerList().getPlayerByName(PLAYER);
		return player != null && player.isAlive() && !ModConstants.isResourceLevel(player.level());
	}

	static void waitInResource(TestServerContext server) {
		server.waitFor(TestSupport::inResource, CREATE_TIMEOUT);
	}

	static void waitOutside(TestServerContext server, int timeout) {
		server.waitFor(TestSupport::outsideAndAlive, timeout);
	}

	static Vec3 position(TestServerContext server) {
		return server.computeOnServer(s -> player(s).position());
	}

	/** 失敗したときの手がかり用に、プレイヤーの状態を文にする。 */
	static String describe(ServerPlayer player) {
		return "health=" + player.getHealth() + ", alive=" + player.isAlive() + ", removed=" + player.isRemoved()
				+ ", mode=" + player.gameMode.getGameModeForPlayer() + ", level=" + player.level().dimension().identifier()
				+ ", pos=" + player.position();
	}

	/** 資源ワールドの中で死なせて、死亡画面が出るのを待つ。 */
	static void dieInResource(ClientGameTestContext ctx, TestServerContext server) {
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
	static void waitRespawnedOnClient(ClientGameTestContext ctx, TestServerContext server) {
		ctx.waitFor(mc -> !(mc.gui.screen() instanceof DeathScreen) && mc.player != null && mc.player.isAlive(), 200);
		// 通信側（connection.player）がプレイヤー一覧の新しいプレイヤーと同じか
		check(server.computeOnServer(s -> player(s).connection.player == player(s)),
				"connection.player should be the respawned player");
	}

	// ---- 資源ワールド ----

	static ResourceWorldManager manager(MinecraftServer server, ResourceDimension dimension) {
		return ResourceWorldManager.get(server, dimension);
	}

	static ResourceWorldState state(MinecraftServer server) {
		return manager(server, ResourceDimension.OVERWORLD).state();
	}

	static void waitDeleted(TestServerContext server, ResourceDimension dimension) {
		server.waitFor(s -> manager(s, dimension).state().status == WorldStatus.NONE, 20 * 60);
	}

	/** どの資源の次元も、自動では削除しない設定。 */
	static Map<String, Object> allManual() {
		return Map.of("deletionTiming", "MANUAL", "netherDeletionTiming", "MANUAL", "endDeletionTiming", "MANUAL");
	}

	/** コマンドで資源の次元に入り、着くまで待つ。 */
	static void enterDimension(ClientGameTestContext ctx, TestServerContext server, ResourceDimension dimension) {
		playerCommand(ctx, "akspareearth enter" + (dimension == ResourceDimension.OVERWORLD ? "" : " " + dimension.commandName()));
		server.waitFor(s -> player(s).level().dimension() == dimension.key(), CREATE_TIMEOUT);
		ctx.waitTicks(20);
	}

	// ---- ポータル ----

	/** 内側 width×height の枠を作り、火をつける。corner は左下のポータルブロックになる位置。 */
	static void lightFrame(TestServerContext server, ResourceKey<Level> level, BlockPos corner, int width, int height,
						   String topBottom, String sides) {
		for (int i = 0; i < width; i++) {
			server.runCommand(setblock(level, corner.offset(i, -1, 0), topBottom));
			server.runCommand(setblock(level, corner.offset(i, height, 0), topBottom));
		}
		for (int j = 0; j < height; j++) {
			server.runCommand(setblock(level, corner.offset(-1, j, 0), sides));
			server.runCommand(setblock(level, corner.offset(width, j, 0), sides));
		}
		server.runCommand(setblock(level, corner, "fire"));
	}

	static String setblock(ResourceKey<Level> level, BlockPos pos, String block) {
		return "execute in " + level.identifier() + " run setblock " + pos.getX() + " " + pos.getY() + " " + pos.getZ()
				+ " minecraft:" + block;
	}

	static boolean isPortal(TestServerContext server, ResourceKey<Level> level, BlockPos pos) {
		return server.computeOnServer(s -> s.getLevel(level).getBlockState(pos).is(Blocks.NETHER_PORTAL));
	}

	static void teleport(TestServerContext server, ResourceKey<Level> level, double x, double y, double z) {
		server.runCommand("execute in " + level.identifier() + " run tp " + PLAYER + " " + x + " " + y + " " + z);
	}

	/** ポータルブロックの中に立たせる。 */
	static void stepInto(TestServerContext server, ResourceKey<Level> level, BlockPos portal) {
		teleport(server, level, portal.getX() + 0.5, portal.getY(), portal.getZ() + 0.5);
	}

	// ---- 判定 ----

	static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}

	static void checkNear(Vec3 actual, Vec3 expected, double tolerance, String what) {
		check(actual.distanceTo(expected) <= tolerance,
				what + ": expected near " + expected + " but was " + actual);
	}
}
