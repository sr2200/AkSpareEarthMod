package com.akf.sparearth.player;

import com.akf.sparearth.AKSpareEarth;
import com.akf.sparearth.ModConstants;
import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.data.ResourceWorldState;
import com.akf.sparearth.text.Messages;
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
 * 強制転送とリスポーン地点の制御（基本設計 8章、詳細設計 7章）。
 * 第 1 層：ログオフ時（LEAVE）。第 2 層：ログイン時（PrepareSpawnTaskMixin → JOIN で確認し直す）。
 */
public final class PlayerGuard {
	/**
	 * 第 2 層で位置を置き換えた人と、仮に出現させた場所（ENTRY_POINT か WORLD_SPAWN）。
	 * JOIN で確認し直して消す。乗り物の読み込みを止めるのにも使う（ServerPlayerLoadMixin）。
	 */
	private static final Map<UUID, ReturnKind> RELOCATED = new ConcurrentHashMap<>();

	private PlayerGuard() {
	}

	/** サーバーの起動・停止のたびに空にする。 */
	public static void reset() {
		RELOCATED.clear();
	}

	// ---- 第 1 層：ログオフ（詳細設計 7.2） ----

	public static void onLeave(ServerPlayer player) {
		ResourceWorldManager manager = ResourceWorldManager.get(player.level().getServer());
		if (manager == null) {
			return;
		}
		if (ModConstants.isResourceLevel(player.level())) {
			manager.entryService().leave(player, LeaveReason.LOGOUT);
		}
		manager.stayTimer().stop(player);
	}

	// ---- 第 2 層：ログイン（詳細設計 7.3） ----

	/**
	 * PrepareSpawnTask.start から呼ばれる。保存された位置が資源ワールドなら、入場地点か EMPTY（スポーン地点）に置き換える。
	 * 資源ワールドが今も存在していても置き換える。
	 */
	public static ServerPlayer.SavedPosition relocateOnLogin(MinecraftServer server, UUID uuid,
															 ServerPlayer.SavedPosition saved) {
		if (saved.dimension().filter(ModConstants::isResourceLevel).isEmpty()) {
			return saved;
		}
		ResourceWorldState state = ResourceWorldState.get(server);
		EntryPoint entry = state.entryPoints.remove(uuid);
		state.setDirty();
		if (entry != null && !ModConstants.isResourceLevel(entry.dimension()) && server.getLevel(entry.dimension()) != null) {
			RELOCATED.put(uuid, ReturnKind.ENTRY_POINT);
			AKSpareEarth.LOGGER.info("Player {} was saved in the resource world. Moving to the entry point.", uuid);
			// Vec2 は (yaw, pitch) の順（バニラの PrepareSpawnTask と同じ）
			return new ServerPlayer.SavedPosition(Optional.of(entry.dimension()), Optional.of(entry.pos()),
					Optional.of(new Vec2(entry.yRot(), entry.xRot())));
		}
		RELOCATED.put(uuid, ReturnKind.WORLD_SPAWN);
		AKSpareEarth.LOGGER.info("Player {} was saved in the resource world. Moving to the world spawn.", uuid);
		return ServerPlayer.SavedPosition.EMPTY;
	}

	/** 第 2 層で位置を置き換えた人か（乗り物を読み込まないため）。 */
	public static boolean wasRelocatedOnLogin(UUID uuid) {
		return RELOCATED.containsKey(uuid);
	}

	/** JOIN：第 2 層で置き換えた人を確認し直し、強制転送したことを通知する（詳細設計 7.3・7.4）。 */
	public static void onJoin(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		ResourceWorldState state = ResourceWorldState.get(server);
		UUID uuid = player.getUUID();

		ReturnKind provisional = RELOCATED.remove(uuid);
		if (provisional != null) {
			ReturnKind kind = recheck(player, provisional);
			player.setPortalCooldown();  // 入場用ポータルの中に戻ったとき、すぐまた入らないように（詳細設計 12.1）
			state.pendingNotify.put(uuid, kind);
			state.setDirty();
		} else if (ModConstants.isResourceLevel(player.level())) {
			// 念のため（第 2 層をすり抜けた場合）
			ReturnDestination.Result result = ReturnDestination.of(player, ReturnKind.RESPAWN_POINT);
			player.teleport(result.transition());
			player.setPortalCooldown();
			state.pendingNotify.put(uuid, result.kind());
			state.setDirty();
		}

		ReturnKind notify = state.pendingNotify.remove(uuid);
		if (notify != null) {
			state.setDirty();
			player.sendSystemMessage(Messages.returnedByLogout(notify));
		}
	}

	private static ReturnKind recheck(ServerPlayer player, ReturnKind provisional) {
		// ワールドのスポーン地点が資源ワールドに設定されていた場合など、資源ワールドに出てしまったとき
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
		ResourceWorldManager manager = ResourceWorldManager.get(player.level().getServer());
		if (manager == null) {
			return;
		}
		if (ModConstants.isResourceLevel(origin)) {
			// /tp など、Mod を通らない移動でも入場地点を消す
			if (manager.state().entryPoints.remove(player.getUUID()) != null) {
				manager.state().setDirty();
			}
			manager.stayTimer().stop(player);
		}
		if (ModConstants.isResourceLevel(destination)) {
			manager.stayTimer().start(player);
			manager.scheduler().onPlayerEntered();
		}
	}

	/** AFTER_RESPAWN。 */
	public static void onRespawn(ServerPlayer oldPlayer, ServerPlayer newPlayer, boolean alive) {
		ResourceWorldManager manager = ResourceWorldManager.get(newPlayer.level().getServer());
		if (manager == null) {
			return;
		}
		if (ModConstants.isResourceLevel(oldPlayer.level())) {
			if (manager.state().entryPoints.remove(oldPlayer.getUUID()) != null) {
				manager.state().setDirty();
			}
			manager.stayTimer().stop(oldPlayer);
		}
		if (ModConstants.isResourceLevel(newPlayer.level())) {
			// 資源ワールドのベッドにリスポーンした（基本設計 12.1）
			manager.stayTimer().start(newPlayer);
			manager.scheduler().onPlayerEntered();
		}
	}

	/** EntitySleepEvents.ALLOW_SETTING_SPAWN：資源ワールドのベッドでリスポーン地点を設定させない（詳細設計 7.6）。 */
	public static boolean allowSettingSpawn(Player player) {
		return !ModConstants.isResourceLevel(player.level()) || ConfigManager.get().allowSetRespawnInResourceWorld;
	}
}
