package com.akf.sparearth.player;

import com.akf.sparearth.command.SpareEarthPermissions;
import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.text.Messages;
import com.akf.sparearth.world.ResourceWorldManager;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 滞在時間の制限（基本設計 8.6、詳細設計 7.8）。
 * 実時間で数え、ボスバーで残り時間を出す。保存しない（ログオフ・停止で必ず資源ワールドから出るため）。
 */
public final class StayTimer {
	/** チャットで予告する残り秒数。 */
	private static final int[] WARN_SECONDS = {600, 300, 60, 30};
	/** 設定を変えたときに、最低限残す時間。 */
	private static final long GRACE_ON_RELOAD_MS = 60_000L;

	private static final class Stay {
		final long enteredAt;
		long deadline;
		long lastWarnedSeconds = Long.MAX_VALUE;
		final ServerBossEvent bar;

		Stay(long enteredAt, long deadline, ServerBossEvent bar) {
			this.enteredAt = enteredAt;
			this.deadline = deadline;
			this.bar = bar;
		}
	}

	private final ResourceWorldManager manager;
	/** 今、資源ワールドにいる人の分だけ。 */
	private final Map<UUID, Stay> stays = new HashMap<>();

	public StayTimer(ResourceWorldManager manager) {
		this.manager = manager;
	}

	private int limitMinutes() {
		return manager.settings().stayLimitMinutes();
	}

	private long limitMs() {
		return limitMinutes() * 60_000L;
	}

	// ---- 数え始め・数え終わり ----

	/**
	 * 滞在時間の制限から外す人か（stayLimitExemptAdmins、基本設計 8.6）。
	 * 管理者（権限 2 以上・ソロプレイの持ち主）とスペクテイター。途中で変わることがあるので毎秒確かめる。
	 */
	public static boolean isExempt(ServerPlayer player) {
		return ConfigManager.get().stayLimitExemptAdmins
				&& (player.isSpectator() || SpareEarthPermissions.isAdmin(player.createCommandSourceStack()));
	}

	public void start(ServerPlayer player) {
		stop(player);
		if (limitMinutes() <= 0) {
			return;  // 制限なし
		}
		if (isExempt(player)) {
			return;  // 除外。除外でなくなったら tickSecond で数え始める
		}
		long now = System.currentTimeMillis();
		ServerBossEvent bar = new ServerBossEvent(UUID.randomUUID(), Messages.stayBar(manager.displayName(), ""),
				BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.PROGRESS);
		bar.setDarkenScreen(false);
		bar.setPlayBossMusic(false);
		bar.setCreateWorldFog(false);
		Stay stay = new Stay(now, now + limitMs(), bar);
		stays.put(player.getUUID(), stay);
		updateBar(stay, now);
		bar.addPlayer(player);
	}

	public void stop(ServerPlayer player) {
		Stay stay = stays.remove(player.getUUID());
		if (stay != null) {
			stay.bar.removeAllPlayers();
		}
	}

	/** SERVER_STOPPING：全員のボスバーを消す。 */
	public void clearAll() {
		for (Stay stay : stays.values()) {
			stay.bar.removeAllPlayers();
		}
		stays.clear();
	}

	/** 残りミリ秒。数えていなければ -1。 */
	public long remainingMs(ServerPlayer player) {
		Stay stay = stays.get(player.getUUID());
		return stay == null ? -1 : Math.max(0, stay.deadline - System.currentTimeMillis());
	}

	// ---- 1 秒ごとの判定（詳細設計 7.8.3） ----

	public void tickSecond() {
		if (limitMinutes() <= 0) {
			if (!stays.isEmpty()) {
				clearAll();
			}
			return;
		}
		// 除外でなくなった人（管理者でなくなった・スペクテイターをやめた）を、その時点から数え始める
		ServerLevel level = manager.level();
		if (level != null) {
			for (ServerPlayer player : new ArrayList<>(level.players())) {
				if (!stays.containsKey(player.getUUID()) && !isExempt(player)) {
					start(player);
				}
			}
		}
		long now = System.currentTimeMillis();
		Iterator<Map.Entry<UUID, Stay>> it = stays.entrySet().iterator();
		List<ServerPlayer> timedOut = new ArrayList<>();
		List<ServerPlayer> timedOutDead = new ArrayList<>();
		while (it.hasNext()) {
			Map.Entry<UUID, Stay> e = it.next();
			Stay stay = e.getValue();
			ServerPlayer player = manager.server().getPlayerList().getPlayer(e.getKey());
			if (player == null || !manager.dimension().key().equals(player.level().dimension()) || isExempt(player)) {
				// 取りこぼしの片付け・除外になった人
				stay.bar.removeAllPlayers();
				it.remove();
				continue;
			}
			long remaining = (long) Math.ceil((stay.deadline - now) / 1000.0);
			if (remaining <= 0) {
				stay.bar.removeAllPlayers();
				it.remove();
				// 死亡画面のままの人はリスポーンさせる（基本設計 8.6）
				(player.isDeadOrDying() ? timedOutDead : timedOut).add(player);
				continue;
			}
			updateBar(stay, now);
			long warn = -1;
			long limitSeconds = limitMs() / 1000;
			for (int w : WARN_SECONDS) {
				if (w >= remaining && w < stay.lastWarnedSeconds && w < limitSeconds) {
					warn = w;
				}
			}
			if (warn > 0) {
				stay.lastWarnedSeconds = warn;
				player.sendSystemMessage(Messages.stayWarning(manager.displayName(), Messages.formatWarning(warn)));
			}
		}
		// 転送すると AFTER_PLAYER_CHANGE_LEVEL で stays が変わるので、回し終わってから行う
		for (ServerPlayer player : timedOut) {
			manager.entryService().leave(player, LeaveReason.TIME_LIMIT);
		}
		for (ServerPlayer player : timedOutDead) {
			respawnTimedOut(player);
		}
	}

	/**
	 * 死亡画面のまま時間切れになった人を、バニラのリスポーンと同じように生き返らせる（基本設計 8.6）。
	 * 行き先はリスポーン地点（帰還ポイントではない）。資源ワールドのベッドに戻った場合は、続けて帰還ポイントへ戻す。
	 */
	private void respawnTimedOut(ServerPlayer player) {
		if (!player.isDeadOrDying() || player.hasDisconnected()) {
			return;  // 待っている間にリスポーンした・ログオフした
		}
		ServerPlayer respawned = ForcedRespawn.respawn(player);
		int limit = limitMinutes();
		ResourceWorldManager inside = ResourceWorldManager.of(respawned.level());
		if (inside != null) {
			inside.entryService().leave(respawned, LeaveReason.TIME_LIMIT);
			return;
		}
		respawned.sendSystemMessage(Messages.respawnedByTimeLimit(limit));
	}

	private void updateBar(Stay stay, long now) {
		long remainingMs = Math.max(0, stay.deadline - now);
		long total = Math.max(1, stay.deadline - stay.enteredAt);
		stay.bar.setName(Messages.stayBar(manager.displayName(), Messages.formatDuration((remainingMs + 999) / 1000)));
		stay.bar.setProgress(Math.clamp((float) remainingMs / total, 0f, 1f));
		stay.bar.setColor(remainingMs < 60_000L ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.GREEN);
	}

	// ---- 設定を変えたとき（詳細設計 7.8.4） ----

	public void onConfigReload(int oldLimitMinutes) {
		int newLimit = limitMinutes();
		if (newLimit <= 0) {
			clearAll();
			return;
		}
		if (oldLimitMinutes <= 0) {
			// 制限なしから変えた：今いる人を、変えた時点から数え始める
			ServerLevel level = manager.level();
			if (level != null) {
				for (ServerPlayer player : new ArrayList<>(level.players())) {
					start(player);
				}
			}
			return;
		}
		long now = System.currentTimeMillis();
		for (Map.Entry<UUID, Stay> e : stays.entrySet()) {
			Stay stay = e.getValue();
			long deadline = stay.enteredAt + newLimit * 60_000L;
			if (deadline < now + GRACE_ON_RELOAD_MS) {
				deadline = now + GRACE_ON_RELOAD_MS;
				ServerPlayer player = manager.server().getPlayerList().getPlayer(e.getKey());
				if (player != null) {
					player.sendSystemMessage(Messages.stayLimitChanged(manager.displayName()));
				}
			}
			stay.deadline = deadline;
			stay.lastWarnedSeconds = Long.MAX_VALUE;
			updateBar(stay, now);
		}
	}
}
