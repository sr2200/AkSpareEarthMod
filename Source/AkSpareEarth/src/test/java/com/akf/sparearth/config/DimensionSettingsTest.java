package com.akf.sparearth.config;

import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

class DimensionSettingsTest {
	private static DimensionSettings with(String dailyResetTime, String worldName) {
		return new DimensionSettings(true, DeletionTiming.DAILY, 60, 1440, dailyResetTime, 300, false, 10000, 0, 90, worldName);
	}

	@Test
	void dailyResetLocalTime() {
		assertEquals(LocalTime.of(6, 30), with("06:30", "x").dailyResetLocalTime());
		// 読めなければ 04:00
		assertEquals(LocalTime.of(4, 0), with("bad", "x").dailyResetLocalTime());
		assertEquals(LocalTime.of(4, 0), with(null, "x").dailyResetLocalTime());
	}

	@Test
	void formatWorldName() {
		assertEquals("資源ワールド 第 3 世代", with("04:00", SpareEarthConfig.DEFAULT_WORLD_NAME).formatWorldName(3));
		assertEquals("Gen 12 / 12", with("04:00", "Gen {n} / {n}").formatWorldName(12));
		assertEquals("固定の名前", with("04:00", "固定の名前").formatWorldName(5));
	}
}
