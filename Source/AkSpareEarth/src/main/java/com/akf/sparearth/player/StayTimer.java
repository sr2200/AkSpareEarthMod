package com.akf.sparearth.player;

import com.akf.sparearth.command.SpareEarthPermissions;
import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.config.SpareEarthConfig;
import com.akf.sparearth.data.WorldStatus;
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
 * 実時間で数え、ボスバーで残り時間を出す。使った時間は出た時に ResourceWorldState.stays へ残し、
 * 同じ世代に入り直したら続きから数える（stayCarryOver）。外にいる間は stayRecoveryPercent の割合で戻る。
 */
public final class StayTimer {
	/** チャットで予告する残り秒数。 */
	private static final int[] WARN_SECONDS = {600, 300, 60, 30};
	/** 設定を変えたときに、最低限残す時間。 */
	private static final long GRACE_ON_RELOAD_MS = 60_000L;
	/** 入るのに要る残り時間（制限が短い時は、その 10 分の 1）。すぐ追い出される入場を防ぐ。 */
	private static final long MIN_ENTRY_MS = 60_000L;

	private static final class Stay {
		/** 入った時点の記録（asOf = 入った時刻）。 */
		StayRecord record;
		long lastWarnedSeconds = Long.MAX_VALUE;
		final ServerBossEvent bar;

		Stay(StayRecord record, ServerBossEvent bar) {
			this.record = record;
			this.bar = bar;
		}

		long deadline(long limitMs) {
			return record.asOf() + record.remaining(limitMs);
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

	// ---- 記録 ----

	/** 外にいる人が now に入るとしたら、の記録。 */
	private StayRecord atEntry(UUID uuid, long now) {
		StayRecord stored = manager.state().stays.getOrDefault(uuid, StayRecord.EMPTY);
		SpareEarthConfig config = ConfigManager.get();
		return config.stayCarryOver
				? stored.recovered(now, config.stayRecoveryPercent)
				: new StayRecord(0, stored.bonusMs(), now);
	}

	private void store(UUID uuid, StayRecord record) {
		manager.state().stays.put(uuid, record);
		manager.state().setDirty();
	}

	/** 数えるのをやめて、使った時間を残す。 */
	private void finish(UUID uuid, Stay stay) {
		stay.bar.removeAllPlayers();
		store(uuid, stay.record.spent(System.currentTimeMillis()));
	}

	private boolean hasGeneration() {
		return manager.status() == WorldStatus.ACTIVE || manager.status() == WorldStatus.PENDING_DELETE;
	}

	/**
	 * 入れるようになるまでの時間（ミリ秒）。今入れるなら 0、この世代ではもう入れないなら -1。
	 *
	 * @param extraMs 入る時に足す時間
	 */
	public long waitBeforeEntry(ServerPlayer player, long extraMs) {
		if (limitMinutes() <= 0 || !hasGeneration() || isExempt(player)) {
			return 0;
		}
		long needed = Math.min(MIN_ENTRY_MS, limitMs() / 10);
		StayRecord record = atEntry(player.getUUID(), System.currentTimeMillis()).withBonus(extraMs);
		long missing = needed - (limitMs() + record.bonusMs() - record.usedMs());
		if (missing <= 0) {
			return 0;
		}
		SpareEarthConfig config = ConfigManager.get();
		boolean recovers = config.stayCarryOver && config.stayRecoveryPercent > 0 && missing <= record.usedMs();
		return recovers ? Math.max(1, (long) (missing / (config.stayRecoveryPercent / 100.0))) : -1;
	}

	/** 今の世代にあとどれだけいられるか（外にいる人も）。制限が無い・世代が無いなら -1。 */
	public long availableMs(ServerPlayer player) {
		if (limitMinutes() <= 0 || !hasGeneration() || isExempt(player)) {
			return -1;
		}
		long inside = remainingMs(player);
		return inside >= 0 ? inside : atEntry(player.getUUID(), System.currentTimeMillis()).remaining(limitMs());
	}

	/** 今の世代の滞在時間を延ばす（負なら縮める）。外にいる人にも使える。制限が無い・世代が無いなら false。 */
	public boolean extend(ServerPlayer player, long millis) {
		if (limitMinutes() <= 0 || !hasGeneration()) {
			return false;
		}
		UUID uuid = player.getUUID();
		Stay stay = stays.get(uuid);
		if (stay == null) {
			store(uuid, manager.state().stays.getOrDefault(uuid, StayRecord.EMPTY).withBonus(millis));
			return true;
		}
		stay.record = stay.record.withBonus(millis);
		stay.lastWarnedSeconds = Long.MAX_VALUE;
		updateBar(stay, System.currentTimeMillis());
		return true;
	}

	/** 延ばした分も入れた制限時間（分。時間切れの知らせに出す）。 */
	public int allowanceMinutes(UUID uuid) {
		long bonus = manager.state().stays.getOrDefault(uuid, StayRecord.EMPTY).bonusMs();
		return (int) Math.max(0, Math.round((limitMs() + bonus) / 60_000.0));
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
		Stay stay = new Stay(atEntry(player.getUUID(), now), bar);
		stays.put(player.getUUID(), stay);
		updateBar(stay, now);
		bar.addPlayer(player);
	}

	public void stop(ServerPlayer player) {
		Stay stay = stays.remove(player.getUUID());
		if (stay != null) {
			finish(player.getUUID(), stay);
		}
	}

	/** SERVER_STOPPING：全員のボスバーを消す。 */
	public void clearAll() {
		stays.forEach(this::finish);
		stays.clear();
	}

	/** 残りミリ秒。数えていなければ -1。 */
	public long remainingMs(ServerPlayer player) {
		Stay stay = stays.get(player.getUUID());
		return stay == null ? -1 : Math.max(0, stay.deadline(limitMs()) - System.currentTimeMillis());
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
				finish(e.getKey(), stay);
				it.remove();
				continue;
			}
			long remaining = (long) Math.ceil((stay.deadline(limitMs()) - now) / 1000.0);
			if (remaining <= 0) {
				finish(e.getKey(), stay);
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
		int limit = allowanceMinutes(respawned.getUUID());
		ResourceWorldManager inside = ResourceWorldManager.of(respawned.level());
		if (inside != null) {
			inside.entryService().leave(respawned, LeaveReason.TIME_LIMIT);
			return;
		}
		respawned.sendSystemMessage(Messages.respawnedByTimeLimit(limit));
	}

	private void updateBar(Stay stay, long now) {
		long remainingMs = Math.max(0, stay.deadline(limitMs()) - now);
		long total = Math.max(1, limitMs() + stay.record.bonusMs());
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
			long spare = stay.record.asOf() + limitMs() + stay.record.bonusMs() - stay.record.usedMs() - now;
			if (spare < GRACE_ON_RELOAD_MS) {
				stay.record = stay.record.withBonus(GRACE_ON_RELOAD_MS - spare);
				ServerPlayer player = manager.server().getPlayerList().getPlayer(e.getKey());
				if (player != null) {
					player.sendSystemMessage(Messages.stayLimitChanged(manager.displayName()));
				}
			}
			stay.lastWarnedSeconds = Long.MAX_VALUE;
			updateBar(stay, now);
		}
	}
}
