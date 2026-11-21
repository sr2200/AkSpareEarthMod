package com.akf.sparearth.schedule;

import com.akf.sparearth.AKSpareEarth;
import com.akf.sparearth.config.DeletionTiming;
import com.akf.sparearth.config.DimensionSettings;
import com.akf.sparearth.data.ResourceWorldState;
import com.akf.sparearth.data.WorldStatus;
import com.akf.sparearth.text.Messages;
import com.akf.sparearth.world.ResourceWorldManager;
import net.minecraft.server.level.ServerLevel;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/** 削除条件の判定と予告（基本設計 7章、詳細設計 8.3）。1 秒に 1 回判定する。 */
public final class DeletionScheduler {
	/** 削除の予告を出す残り秒数。 */
	private static final int[] WARN_SECONDS = {300, 60, 10, 5, 4, 3, 2, 1};

	private final ResourceWorldManager manager;

	/** ON_EMPTY：誰もいない状態が続いた秒数（サーバーの tick で数えるので、一時停止中は進まない）。 */
	private int emptySeconds;
	/** ON_EMPTY：この世代に誰かが入ったことがあるか（誰も入っていない世代は消さない）。 */
	private boolean everEntered;
	/** ON_EMPTY：前の判定で中に誰かいたか（最後の 1 人が出たときに予告するため）。 */
	private boolean occupied;
	/** 最後に出した予告（秒）。 */
	private long lastWarnedSeconds = Long.MAX_VALUE;

	public DeletionScheduler(ResourceWorldManager manager) {
		this.manager = manager;
	}

	// ---- 削除予定時刻 ----

	/** 世代を作ったとき・設定を読み直したときの削除予定時刻（INTERVAL / DAILY 以外は 0）。 */
	public long computeDeleteAt(long createdAt, DimensionSettings config) {
		return switch (config.deletionTiming()) {
			case INTERVAL -> createdAt + config.intervalMinutes() * 60_000L;
			case DAILY -> nextDailyReset(createdAt, config.dailyResetLocalTime());
			default -> 0L;
		};
	}

	/** reset cancel のあとの削除予定時刻（次の周期）。 */
	public long nextDeleteAtAfterCancel(long now, DimensionSettings config) {
		return switch (config.deletionTiming()) {
			case INTERVAL -> now + config.intervalMinutes() * 60_000L;
			case DAILY -> nextDailyReset(now + 1000L, config.dailyResetLocalTime());
			default -> 0L;
		};
	}

	/** time のあとで最初に来る resetTime（サーバーのタイムゾーン）。 */
	static long nextDailyReset(long time, LocalTime resetTime) {
		ZoneId zone = ZoneId.systemDefault();
		LocalDateTime base = LocalDateTime.ofInstant(Instant.ofEpochMilli(time), zone);
		ZonedDateTime candidate = base.toLocalDate().atTime(resetTime).atZone(zone);
		if (!candidate.toInstant().isAfter(Instant.ofEpochMilli(time))) {
			candidate = base.toLocalDate().plusDays(1).atTime(resetTime).atZone(zone);
		}
		return candidate.toInstant().toEpochMilli();
	}

	// ---- 状態が変わったとき ----

	public void onCreated() {
		emptySeconds = 0;
		occupied = false;
		everEntered = false;
		lastWarnedSeconds = Long.MAX_VALUE;
	}

	/** 起動時に開き直したとき。中に誰もいなければ、猶予時間のあとで消す。 */
	public void onRestored() {
		emptySeconds = 0;
		occupied = false;
		everEntered = true;
		lastWarnedSeconds = Long.MAX_VALUE;
	}

	public void onDeletionStarted() {
		emptySeconds = 0;
		occupied = false;
		lastWarnedSeconds = Long.MAX_VALUE;
	}

	/**
	 * プレイヤーが資源ワールドに入った（AFTER_PLAYER_CHANGE_LEVEL・AFTER_RESPAWN）。
	 * 判定は 1 秒に 1 回なので、1 秒以内に出た人も「中にいた」として、最後の 1 人が出たときの予告を出せるようにする。
	 */
	public void onPlayerEntered() {
		everEntered = true;
		occupied = true;
		emptySeconds = 0;
	}

	public void onCancelled() {
		lastWarnedSeconds = Long.MAX_VALUE;
	}

	public void onConfigReloaded() {
		ResourceWorldState state = manager.state();
		// 予告中に、予告しないモードや予告の範囲外に変わったら稼働中に戻す
		if (state.status == WorldStatus.PENDING_DELETE) {
			DimensionSettings config = manager.settings();
			long remaining = state.deleteAt - System.currentTimeMillis();
			if (!config.deletionTiming().isScheduled() || remaining > config.warningSeconds() * 1000L) {
				state.status = WorldStatus.ACTIVE;
				state.setDirty();
			}
		}
		lastWarnedSeconds = Long.MAX_VALUE;
	}

	// ---- 1 秒ごとの判定 ----

	public void tickSecond() {
		ResourceWorldState state = manager.state();
		if (state.status != WorldStatus.ACTIVE && state.status != WorldStatus.PENDING_DELETE) {
			return;
		}
		ServerLevel level = manager.level();
		if (level == null) {
			return;  // 作成待ち
		}
		DimensionSettings config = manager.settings();
		switch (config.deletionTiming()) {
			case ON_EMPTY -> tickOnEmpty(level, config);
			case INTERVAL, DAILY -> tickScheduled(state, config);
			default -> {
			}
		}
	}

	private void tickOnEmpty(ServerLevel level, DimensionSettings config) {
		boolean empty = level.players().isEmpty() && !manager.entryService().hasPendingEntries();
		if (!empty) {
			everEntered = true;
			occupied |= !level.players().isEmpty();  // 入場の準備中だけなら、まだ中にいたことにしない
			emptySeconds = 0;
			return;
		}
		if (!everEntered) {
			return;
		}
		emptySeconds++;
		if (occupied) {
			// 最後の 1 人が出た：猶予時間を予告する（基本設計 7.1）。起動時に開き直しただけのときは出さない
			occupied = false;
			if (config.emptyGraceSeconds() > emptySeconds) {
				manager.broadcast(Messages.emptyWarning(manager.displayName(), Messages.formatWarning(config.emptyGraceSeconds())));
			}
		}
		if (emptySeconds >= config.emptyGraceSeconds()) {
			AKSpareEarth.LOGGER.info("{} is empty for {} seconds. Deleting.", manager.dimension().key().identifier(), emptySeconds);
			manager.startDeletion();
		}
	}

	private void tickScheduled(ResourceWorldState state, DimensionSettings config) {
		if (state.deleteAt <= 0) {
			state.deleteAt = computeDeleteAt(state.createdAt, config);
			state.setDirty();
		}
		long now = System.currentTimeMillis();
		long remaining = (long) Math.ceil((state.deleteAt - now) / 1000.0);
		if (remaining <= 0) {
			AKSpareEarth.LOGGER.info("{} reached its reset time. Deleting.", manager.dimension().key().identifier());
			manager.startDeletion();
			return;
		}
		if (config.warningSeconds() <= 0 || remaining > config.warningSeconds()) {
			return;
		}
		if (state.status == WorldStatus.ACTIVE) {
			// 予告を始める。入場を止める
			state.status = WorldStatus.PENDING_DELETE;
			state.setDirty();
			lastWarnedSeconds = remaining;
			manager.broadcast(Messages.deleteWarning(manager.displayName(), Messages.formatWarning(remaining)));
			return;
		}
		long warn = -1;
		for (int w : WARN_SECONDS) {
			if (w >= remaining && w < lastWarnedSeconds && w <= config.warningSeconds()) {
				warn = w;  // 小さいほうへ更新していき、条件に合う最小の値を選ぶ
			}
		}
		if (warn > 0) {
			lastWarnedSeconds = warn;
			manager.broadcast(Messages.deleteWarning(manager.displayName(), Messages.formatWarning(warn)));
		}
	}

	/** /akspareearth info 用：次の削除の説明。 */
	public DeletionTiming timing() {
		return manager.settings().deletionTiming();
	}
}
