package com.akf.sparearth.config;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * 設定値（基本設計 9.2）。フィールド名がそのまま JSON のキーになる。
 * 値の範囲は詳細設計 11.2。
 */
public final class SpareEarthConfig {
	public static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

	public DeletionTiming deletionTiming = DeletionTiming.ON_EMPTY;
	public int emptyGraceSeconds = 60;
	public int intervalMinutes = 1440;
	public String dailyResetTime = "04:00";
	public int warningSeconds = 300;
	public boolean regenerateImmediately = false;
	public int worldBorderDiameter = 10000;
	public boolean allowSetRespawnInResourceWorld = false;
	public boolean allowPortals = false;
	public int enterPermissionLevel = 0;
	public int enterCooldownSeconds = 0;
	public int stayLimitMinutes = 90;
	public boolean announceSeed = false;
	public boolean sleepSkipsNight = true;
	public boolean disableJourneyMap = true;

	/** dailyResetTime を時刻にする。読めなければ null。 */
	public static LocalTime parseTime(String text) {
		if (text == null) {
			return null;
		}
		try {
			return LocalTime.parse(text.trim(), TIME_FORMAT);
		} catch (DateTimeParseException e) {
			return null;
		}
	}

	public LocalTime dailyResetLocalTime() {
		LocalTime time = parseTime(dailyResetTime);
		return time != null ? time : LocalTime.of(4, 0);
	}

	public SpareEarthConfig copy() {
		SpareEarthConfig c = new SpareEarthConfig();
		c.deletionTiming = deletionTiming;
		c.emptyGraceSeconds = emptyGraceSeconds;
		c.intervalMinutes = intervalMinutes;
		c.dailyResetTime = dailyResetTime;
		c.warningSeconds = warningSeconds;
		c.regenerateImmediately = regenerateImmediately;
		c.worldBorderDiameter = worldBorderDiameter;
		c.allowSetRespawnInResourceWorld = allowSetRespawnInResourceWorld;
		c.allowPortals = allowPortals;
		c.enterPermissionLevel = enterPermissionLevel;
		c.enterCooldownSeconds = enterCooldownSeconds;
		c.stayLimitMinutes = stayLimitMinutes;
		c.announceSeed = announceSeed;
		c.sleepSkipsNight = sleepSkipsNight;
		c.disableJourneyMap = disableJourneyMap;
		return c;
	}
}
