package com.akf.sparearth.gametest;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.config.SpareEarthConfig;
import com.akf.sparearth.data.ResourceWorldState;
import com.akf.sparearth.world.ResourceWorldManager;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.locale.Language;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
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

	/**
	 * デフォルト値に overrides を上書きした設定ファイルを書き、/akspareearth reload で読み直す。
	 * 前のテストの設定は残らない。世代のテーマは、overrides に無ければ付けない。
	 */
	static void writeConfig(TestServerContext server, Map<String, Object> overrides) {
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
		server.runCommand("akspareearth reload");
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

	static ResourceWorldState state(MinecraftServer server) {
		return ResourceWorldManager.get(server, com.akf.sparearth.world.ResourceDimension.OVERWORLD).state();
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
