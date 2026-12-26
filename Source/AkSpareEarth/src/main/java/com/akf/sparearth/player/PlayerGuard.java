package com.akf.sparearth.player;

import com.akf.sparearth.AKSpareEarth;
import com.akf.sparearth.ModConstants;
import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.data.ResourceWorldState;
import com.akf.sparearth.text.Messages;
import com.akf.sparearth.world.ApiBridge;
import com.akf.sparearth.world.ResourceDimension;
import com.akf.sparearth.world.ResourceWorldManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec2;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 強制転送とリスポーン地点の制御（基本設計 8章、詳細設計 7章）。資源ワールド・資源ネザーで共通。
 * 第 1 層：ログオフ時（LEAVE）。第 2 層：ログイン時（PrepareSpawnTaskMixin → JOIN で確認し直す）。
 */
public final class PlayerGuard {
	/** 第 2 層で位置を置き換えた人の記録。どの次元にいたか（通知の登録先）と、仮に出現させた場所。 */
	private record Relocation(ResourceDimension from, ReturnKind provisional) {
	}

	/**
	 * 第 2 層で位置を置き換えた人。JOIN で確認し直して消す。乗り物の読み込みを止めるのにも使う（ServerPlayerLoadMixin）。
	 */
	private static final Map<UUID, Relocation> RELOCATED = new ConcurrentHashMap<>();

	private PlayerGuard() {
	}

	/** サーバーの起動・停止のたびに空にする。 */
	public static void reset() {
		RELOCATED.clear();
	}

	// ---- 第 1 層：ログオフ（詳細設計 7.2） ----

	public static void onLeave(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		ResourceWorldManager inside = ResourceWorldManager.of(player.level());
		if (inside != null) {
			if (!inside.entryService().leave(player, LeaveReason.LOGOUT)) {
				// 死亡画面のまま：移すのは次のログイン時（第 2 層）だが、ここで出たことにする
				ApiBridge.left(inside, player, LeaveReason.LOGOUT);
			}
		}
		for (ResourceWorldManager m : ResourceWorldManager.all(server)) {
			m.stayTimer().stop(player);
		}
	}

	// ---- 第 2 層：ログイン（詳細設計 7.3） ----

	/**
	 * PrepareSpawnTask.start から呼ばれる。保存された位置が資源ワールド・資源ネザーなら、入場地点か EMPTY（スポーン地点）に置き換える。
	 * その次元が今も存在していても置き換える。
	 */
	public static ServerPlayer.SavedPosition relocateOnLogin(MinecraftServer server, UUID uuid,
															 ServerPlayer.SavedPosition saved) {
		ResourceDimension dimension = saved.dimension().map(ResourceDimension::of).orElse(null);
		if (dimension == null) {
			return saved;
		}
		ResourceWorldState state = ResourceWorldState.get(server, dimension);
		EntryPoint entry = state.entryPoints.remove(uuid);
		state.setDirty();
		if (entry != null && !ModConstants.isResourceLevel(entry.dimension()) && server.getLevel(entry.dimension()) != null) {
			RELOCATED.put(uuid, new Relocation(dimension, ReturnKind.ENTRY_POINT));
			AKSpareEarth.LOGGER.info("Player {} was saved in {}. Moving to the entry point.", uuid, dimension.key().identifier());
			// Vec2 は (yaw, pitch) の順（バニラの PrepareSpawnTask と同じ）
			return new ServerPlayer.SavedPosition(Optional.of(entry.dimension()), Optional.of(entry.pos()),
					Optional.of(new Vec2(entry.yRot(), entry.xRot())));
		}
		RELOCATED.put(uuid, new Relocation(dimension, ReturnKind.WORLD_SPAWN));
		AKSpareEarth.LOGGER.info("Player {} was saved in {}. Moving to the world spawn.", uuid, dimension.key().identifier());
		return ServerPlayer.SavedPosition.EMPTY;
	}

	/** 第 2 層で位置を置き換えた人か（乗り物を読み込まないため）。 */
	public static boolean wasRelocatedOnLogin(UUID uuid) {
		return RELOCATED.containsKey(uuid);
	}

	/** JOIN：第 2 層で置き換えた人を確認し直し、強制転送したことを通知する（詳細設計 7.3・7.4）。 */
	public static void onJoin(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		UUID uuid = player.getUUID();

		Relocation relocation = RELOCATED.remove(uuid);
		if (relocation != null) {
			ReturnKind kind = recheck(player, relocation.provisional());
			player.setPortalCooldown();  // 入場用ポータルの中に戻ったとき、すぐまた入らないように（詳細設計 12.1）
			ResourceWorldState state = ResourceWorldState.get(server, relocation.from());
			state.pendingNotify.put(uuid, kind);
			state.setDirty();
		} else {
			ResourceDimension inside = ResourceDimension.of(player.level());
			if (inside != null) {
				// 念のため（第 2 層をすり抜けた場合）
				ReturnDestination.Result result = ReturnDestination.of(player, ReturnKind.RESPAWN_POINT);
				player.teleport(result.transition());
				player.setPortalCooldown();
				ResourceWorldState state = ResourceWorldState.get(server, inside);
				state.pendingNotify.put(uuid, result.kind());
				state.setDirty();
			}
		}

		for (ResourceDimension d : ResourceDimension.values()) {
			ResourceWorldState state = ResourceWorldState.get(server, d);
			ReturnKind notify = state.pendingNotify.remove(uuid);
			if (notify != null) {
				state.setDirty();
				player.sendSystemMessage(Messages.returnedByLogout(Messages.nameOf(d), notify));
			}
		}
	}

	private static ReturnKind recheck(ServerPlayer player, ReturnKind provisional) {
		// ワールドのスポーン地点が資源ワールドに設定されていた場合など、使い捨ての次元に出てしまったとき
		if (ModConstants.isResourceLevel(player.level())) {
			ReturnDestination.Result result = ReturnDestination.of(player, ReturnKind.RESPAWN_POINT);
			player.teleport(result.transition());
			return result.kind();
		}
		if (provisional == ReturnKind.ENTRY_POINT) {
			// 入場地点がふさがっていれば、リスポーン地点以降へ
			if (ReturnDestination.isFree(player.level(), player, player.position())) {
				return ReturnKind.ENTRY_POINT;
			}
			ReturnDestination.Result result = ReturnDestination.of(player, ReturnKind.RESPAWN_POINT);
			player.teleport(result.transition());
			return result.kind();
		}
		// スポーン地点に出現させた場合：リスポーン地点が使えればそこへ
		ReturnDestination.Result result = ReturnDestination.of(player, ReturnKind.RESPAWN_POINT);
		if (result.kind() == ReturnKind.RESPAWN_POINT) {
			player.teleport(result.transition());
		}
		return result.kind();
	}

	// ---- 移動・リスポーン（詳細設計 7.7・7.8.2） ----

	/** AFTER_PLAYER_CHANGE_LEVEL。 */
	public static void onChangeLevel(ServerPlayer player, ServerLevel origin, ServerLevel destination) {
		ResourceWorldManager from = ResourceWorldManager.of(origin);
		if (from != null) {
			// /tp など、Mod を通らない移動でも入場地点を消す
			if (from.state().entryPoints.remove(player.getUUID()) != null) {
				from.state().setDirty();
			}
			from.stayTimer().stop(player);
			ApiBridge.left(from, player, from.entryService().leaving());
		}
		ResourceWorldManager to = ResourceWorldManager.of(destination);
		if (to != null) {
			to.stayTimer().start(player);
			to.scheduler().onPlayerEntered();
			ApiBridge.entered(to, player);
		}
	}

	/** AFTER_RESPAWN。 */
	public static void onRespawn(ServerPlayer oldPlayer, ServerPlayer newPlayer, boolean alive) {
		ResourceWorldManager from = ResourceWorldManager.of(oldPlayer.level());
		if (from != null) {
			if (from.state().entryPoints.remove(oldPlayer.getUUID()) != null) {
				from.state().setDirty();
			}
			from.stayTimer().stop(oldPlayer);
		}
		ResourceWorldManager to = ResourceWorldManager.of(newPlayer.level());
		if (to != null) {
			// 資源ワールドのベッド・資源ネザーのリスポーンアンカーにリスポーンした（基本設計 12.1）
			to.stayTimer().start(newPlayer);
			to.scheduler().onPlayerEntered();
		}
		if (from != to) {
			if (from != null) {
				ApiBridge.respawnedOutside(from, newPlayer);
			}
			if (to != null) {
				ApiBridge.entered(to, newPlayer);
			}
		}
	}

	/** EntitySleepEvents.ALLOW_SETTING_SPAWN：資源ワールドのベッドでリスポーン地点を設定させない（詳細設計 7.6）。 */
	public static boolean allowSettingSpawn(Player player) {
		return !ModConstants.isResourceLevel(player.level()) || ConfigManager.get().allowSetRespawnInResourceWorld;
	}
}
