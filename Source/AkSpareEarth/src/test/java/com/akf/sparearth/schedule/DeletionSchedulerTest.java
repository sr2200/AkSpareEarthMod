package com.akf.sparearth.schedule;

import com.akf.sparearth.config.DeletionTiming;
import com.akf.sparearth.config.DimensionSettings;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

class DeletionSchedulerTest {
	private static final ZoneId ZONE = ZoneId.systemDefault();

	/** サーバーのタイムゾーンでの日時をエポックミリ秒にする。 */
	private static long at(int year, int month, int day, int hour, int minute) {
		return LocalDateTime.of(year, month, day, hour, minute).atZone(ZONE).toInstant().toEpochMilli();
	}

	private static DimensionSettings settings(DeletionTiming timing, int intervalMinutes, String dailyResetTime) {
		return new DimensionSettings(true, timing, 60, intervalMinutes, dailyResetTime, 300, false, 10000, 0, 90, "x");
	}

	// manager を使わないメソッドだけを試す
	private final DeletionScheduler scheduler = new DeletionScheduler(null);

	/** 取り消したあとの削除予定時刻（開き直しても、保存した数え始めから同じ時刻になる）。 */
	private long deleteAtAfterCancel(long now, long cancelledAt, DimensionSettings config) {
		return scheduler.computeDeleteAt(scheduler.countFromAfterCancel(now, cancelledAt, config), config);
	}

	@Test
	void nextDailyResetLaterToday() {
		assertEquals(at(2026, 12, 3, 4, 0), DeletionScheduler.nextDailyReset(at(2026, 12, 3, 1, 0), LocalTime.of(4, 0)));
	}

	@Test
	void nextDailyResetTomorrow() {
		assertEquals(at(2026, 12, 4, 4, 0), DeletionScheduler.nextDailyReset(at(2026, 12, 3, 5, 0), LocalTime.of(4, 0)));
	}

	@Test
	void nextDailyResetAtExactTimeIsTomorrow() {
		// ちょうどその時刻なら次の日（作った瞬間に消さない）
		assertEquals(at(2026, 12, 4, 4, 0), DeletionScheduler.nextDailyReset(at(2026, 12, 3, 4, 0), LocalTime.of(4, 0)));
	}

	@Test
	void nextDailyResetCrossesMonthAndYear() {
		assertEquals(at(2027, 1, 1, 0, 0), DeletionScheduler.nextDailyReset(at(2026, 12, 31, 23, 59), LocalTime.MIDNIGHT));
	}

	@Test
	void computeDeleteAt() {
		long created = at(2026, 12, 3, 10, 0);
		assertEquals(created + 90 * 60_000L, scheduler.computeDeleteAt(created, settings(DeletionTiming.INTERVAL, 90, "04:00")));
		assertEquals(at(2026, 12, 4, 4, 0), scheduler.computeDeleteAt(created, settings(DeletionTiming.DAILY, 90, "04:00")));
		assertEquals(at(2026, 12, 3, 12, 30), scheduler.computeDeleteAt(created, settings(DeletionTiming.DAILY, 90, "12:30")));
		// 読めない時刻は 04:00
		assertEquals(at(2026, 12, 4, 4, 0), scheduler.computeDeleteAt(created, settings(DeletionTiming.DAILY, 90, "bad")));
		assertEquals(0L, scheduler.computeDeleteAt(created, settings(DeletionTiming.ON_EMPTY, 90, "04:00")));
		assertEquals(0L, scheduler.computeDeleteAt(created, settings(DeletionTiming.ON_SERVER_STOP, 90, "04:00")));
		assertEquals(0L, scheduler.computeDeleteAt(created, settings(DeletionTiming.MANUAL, 90, "04:00")));
	}

	@Test
	void computeDeleteAtLongIntervalDoesNotOverflow() {
		long created = at(2026, 12, 3, 10, 0);
		assertEquals(created + 525600L * 60_000L, scheduler.computeDeleteAt(created, settings(DeletionTiming.INTERVAL, 525600, "04:00")));
	}

	@Test
	void deleteAtAfterCancel() {
		long now = at(2026, 12, 3, 10, 0);
		assertEquals(now + 60 * 60_000L, deleteAtAfterCancel(now, now + 60_000L, settings(DeletionTiming.INTERVAL, 60, "04:00")));
		assertEquals(at(2026, 12, 4, 4, 0), deleteAtAfterCancel(now, 0, settings(DeletionTiming.DAILY, 60, "04:00")));
		assertEquals(0L, deleteAtAfterCancel(now, 0, settings(DeletionTiming.ON_EMPTY, 60, "04:00")));
	}

	@Test
	void cancelAtResetTimeSkipsToNextDay() {
		// 予告中（予定時刻の前）に取り消したら、同じ日の同じ時刻ではなく、次の日にする
		long cancelledAt = at(2026, 12, 3, 4, 0);
		assertEquals(at(2026, 12, 4, 4, 0), deleteAtAfterCancel(at(2026, 12, 3, 3, 56), cancelledAt, settings(DeletionTiming.DAILY, 60, "04:00")));
		assertEquals(at(2026, 12, 4, 4, 0), deleteAtAfterCancel(cancelledAt - 500, cancelledAt, settings(DeletionTiming.DAILY, 60, "04:00")));
	}
}
