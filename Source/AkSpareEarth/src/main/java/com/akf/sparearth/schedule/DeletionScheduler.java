package com.akf.sparearth.schedule;

import com.akf.sparearth.AKSpareEarth;
import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.config.DeletionTiming;
import com.akf.sparearth.config.SpareEarthConfig;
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
	/** 最後に出した予告（秒）。 */
	private long lastWarnedSeconds = Long.MAX_VALUE;

	public DeletionScheduler(ResourceWorldManager manager) {
		this.manager = manager;
	}

	// ---- 削除予定時刻 ----

	/** 世代を作ったとき・設定を読み直したときの削除予定時刻（INTERVAL / DAILY 以外は 0）。 */
	public long computeDeleteAt(long createdAt, SpareEarthConfig config) {
		return switch (config.deletionTiming) {
			case INTERVAL -> createdAt + config.intervalMinutes * 60_000L;
			case DAILY -> nextDailyReset(createdAt, config.dailyResetLocalTime());
			default -> 0L;
		};
	}

	/** reset cancel のあとの削除予定時刻（次の周期）。 */
	public long nextDeleteAtAfterCancel(long now, SpareEarthConfig config) {
		return switch (config.deletionTiming) {
			case INTERVAL -> now + config.intervalMinutes * 60_000L;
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
		everEntered = false;
		lastWarnedSeconds = Long.MAX_VALUE;
	}

	/** 起動時に開き直したとき。中に誰もいなければ、猶予時間のあとで消す。 */
	public void onRestored() {
		emptySeconds = 0;
		everEntered = true;
		lastWarnedSeconds = Long.MAX_VALUE;
	}

	public void onDeletionStarted() {
		emptySeconds = 0;
		lastWarnedSeconds = Long.MAX_VALUE;
	}

	public void onCancelled() {
		lastWarnedSeconds = Long.MAX_VALUE;
	}

	public void onConfigReloaded() {
		ResourceWorldState state = manager.state();
		// 予告中に、予告しないモードや予告の範囲外に変わったら稼働中に戻す
		if (state.status == WorldStatus.PENDING_DELETE) {
			SpareEarthConfig config = ConfigManager.get();
			long remaining = state.deleteAt - System.currentTimeMillis();
			if (!config.deletionTiming.isScheduled() || remaining > config.warningSeconds * 1000L) {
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
		SpareEarthConfig config = ConfigManager.get();
		switch (config.deletionTiming) {
			case ON_EMPTY -> tickOnEmpty(level, config);
			case INTERVAL, DAILY -> tickScheduled(state, config);
			default -> {
			}
		}
	}

	private void tickOnEmpty(ServerLevel level, SpareEarthConfig config) {
		boolean empty = level.players().isEmpty() && !manager.entryService().hasPendingEntries();
		if (!empty) {
			everEntered = true;
			emptySeconds = 0;
			return;
		}
		if (!everEntered) {
			return;
		}
		emptySeconds++;
		if (emptySeconds >= config.emptyGraceSeconds) {
			AKSpareEarth.LOGGER.info("Resource world is empty for {} seconds. Deleting.", emptySeconds);
			manager.startDeletion();
		}
	}

	private void tickScheduled(ResourceWorldState state, SpareEarthConfig config) {
		if (state.deleteAt <= 0) {
			state.deleteAt = computeDeleteAt(state.createdAt, config);
			state.setDirty();
		}
		long now = System.currentTimeMillis();
		long remaining = (long) Math.ceil((state.deleteAt - now) / 1000.0);
		if (remaining <= 0) {
			AKSpareEarth.LOGGER.info("Resource world reached its reset time. Deleting.");
			manager.startDeletion();
			return;
		}
		if (config.warningSeconds <= 0 || remaining > config.warningSeconds) {
			return;
		}
		if (state.status == WorldStatus.ACTIVE) {
			// 予告を始める。入場を止める
			state.status = WorldStatus.PENDING_DELETE;
			state.setDirty();
			lastWarnedSeconds = remaining;
			manager.broadcast(Messages.deleteWarning(Messages.formatWarning(remaining)));
			return;
		}
		long warn = -1;
		for (int w : WARN_SECONDS) {
			if (w >= remaining && w < lastWarnedSeconds && w <= config.warningSeconds) {
				warn = w;  // 小さいほうへ更新していき、条件に合う最小の値を選ぶ
			}
		}
		if (warn > 0) {
			lastWarnedSeconds = warn;
			manager.broadcast(Messages.deleteWarning(Messages.formatWarning(warn)));
		}
	}

	/** /akspareearth info 用：次の削除の説明。 */
	public DeletionTiming timing() {
		return ConfigManager.get().deletionTiming;
	}
}
