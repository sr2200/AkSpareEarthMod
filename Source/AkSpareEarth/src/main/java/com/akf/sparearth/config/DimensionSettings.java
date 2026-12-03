package com.akf.sparearth.config;

import java.time.LocalTime;

/**
 * 次元ごとに別の値を持つ設定項目（詳細設計 11.2）。SpareEarthConfig.settings で作る。
 * 資源ワールドは今までの項目（deletionTiming など）、資源ネザーは nether、資源エンドは end で始まる項目の値が入る。
 *
 * @param enabled 使えるか（資源ワールドは常に true）
 */
public record DimensionSettings(
		boolean enabled,
		DeletionTiming deletionTiming,
		int emptyGraceSeconds,
		int intervalMinutes,
		String dailyResetTime,
		int warningSeconds,
		boolean regenerateImmediately,
		int worldBorderDiameter,
		int spawnSpreadRadius,
		int stayLimitMinutes,
		String worldName) {

	/** dailyResetTime を時刻にする。読めなければ 04:00。 */
	public LocalTime dailyResetLocalTime() {
		LocalTime time = SpareEarthConfig.parseTime(dailyResetTime);
		return time != null ? time : LocalTime.of(4, 0);
	}

	/** worldName の {n} を世代番号に置き換える。 */
	public String formatWorldName(long generation) {
		return worldName.replace("{n}", String.valueOf(generation));
	}
}
