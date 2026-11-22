package com.akf.sparearth.config;

import com.akf.sparearth.world.ResourceDimension;
import net.minecraft.resources.Identifier;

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
	/** 管理者（権限 2 以上・ソロプレイの持ち主）とスペクテイターを滞在時間の制限から外すか（基本設計 8.6）。 */
	public boolean stayLimitExemptAdmins = false;
	/** 入場するたびに、出現位置を決まった位置から最大この距離までずらす（基本設計 4.1）。0 でずらさない。 */
	public int spawnSpreadRadius = 0;
	public boolean announceSeed = false;
	public boolean sleepSkipsNight = true;
	public boolean disableJourneyMap = true;
	/** 入場用ポータルの中の色（#RRGGBB）。クライアント側で使う（詳細設計 12.1）。 */
	public String portalColor = DEFAULT_PORTAL_COLOR;
	/** 資源ワールドの名前の書式。{n} を世代番号に置き換える（基本設計 9.2）。/akspareearth name で世代ごとに上書きできる。 */
	public String worldName = DEFAULT_WORLD_NAME;
	/** 資源ワールドの地形タイプ（ワールドプリセットの ID。基本設計 4.3）。次の世代から反映する。 */
	public String terrainPreset = DEFAULT_TERRAIN_PRESET;

	// ---- 資源ネザー（基本設計 9.2。資源ワールドとは別に管理する） ----

	/** 資源ネザーを使えるようにするか。false にすると、今の世代も削除する。 */
	public boolean netherEnabled = true;
	public DeletionTiming netherDeletionTiming = DeletionTiming.ON_EMPTY;
	public int netherEmptyGraceSeconds = 60;
	public int netherIntervalMinutes = 1440;
	public String netherDailyResetTime = "04:00";
	public int netherWarningSeconds = 300;
	public boolean netherRegenerateImmediately = false;
	public int netherWorldBorderDiameter = 10000;
	public int netherSpawnSpreadRadius = 0;
	public int netherStayLimitMinutes = 90;
	public String netherWorldName = DEFAULT_NETHER_WORLD_NAME;
	/** 資源ネザー用の入場用ポータルの中の色（#RRGGBB）。クライアント側で使う（詳細設計 12.1）。 */
	public String netherPortalColor = DEFAULT_NETHER_PORTAL_COLOR;

	public static final String DEFAULT_PORTAL_COLOR = "#5DBB3F";
	public static final String DEFAULT_NETHER_PORTAL_COLOR = "#E0522C";
	public static final String DEFAULT_TERRAIN_PRESET = "minecraft:normal";
	public static final String DEFAULT_WORLD_NAME = "資源ワールド 第 {n} 世代";
	public static final String DEFAULT_NETHER_WORLD_NAME = "資源ネザー 第 {n} 世代";
	/** 名前の長さの上限（書式・コマンドの名前とも）。 */
	public static final int WORLD_NAME_MAX_LENGTH = 64;

	/** 名前として使えるか（空白だけ・長すぎるものは使えない）。 */
	public static boolean isValidWorldName(String text) {
		return text != null && !text.isBlank() && text.trim().length() <= WORLD_NAME_MAX_LENGTH;
	}

	/** 次元ごとの値（資源ワールドは今までの項目、資源ネザーは nether で始まる項目）。 */
	public DimensionSettings settings(ResourceDimension dimension) {
		return switch (dimension) {
			case OVERWORLD -> new DimensionSettings(true, deletionTiming, emptyGraceSeconds, intervalMinutes,
					dailyResetTime, warningSeconds, regenerateImmediately, worldBorderDiameter, spawnSpreadRadius,
					stayLimitMinutes, worldName);
			case NETHER -> new DimensionSettings(netherEnabled, netherDeletionTiming, netherEmptyGraceSeconds,
					netherIntervalMinutes, netherDailyResetTime, netherWarningSeconds, netherRegenerateImmediately,
					netherWorldBorderDiameter, netherSpawnSpreadRadius, netherStayLimitMinutes, netherWorldName);
		};
	}

	/** #RRGGBB を 0xRRGGBB にする。読めなければ -1。 */
	public static int parseColor(String text) {
		if (text == null) {
			return -1;
		}
		String s = text.trim();
		if (s.length() != 7 || s.charAt(0) != '#') {
			return -1;
		}
		try {
			return Integer.parseInt(s.substring(1), 16);
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/** 0xRRGGBB を #RRGGBB にする。 */
	public static String formatColor(int rgb) {
		return String.format("#%06X", rgb & 0xFFFFFF);
	}

	/** portalColor を 0xRRGGBB にする。読めなければデフォルトの色。 */
	public int portalRgb() {
		int rgb = parseColor(portalColor);
		return rgb >= 0 ? rgb : parseColor(DEFAULT_PORTAL_COLOR);
	}

	/** netherPortalColor を 0xRRGGBB にする。読めなければデフォルトの色。 */
	public int netherPortalRgb() {
		int rgb = parseColor(netherPortalColor);
		return rgb >= 0 ? rgb : parseColor(DEFAULT_NETHER_PORTAL_COLOR);
	}

	/** その次元へ行く入場用ポータルの色（0xRRGGBB）。 */
	public int portalRgb(ResourceDimension dimension) {
		return dimension == ResourceDimension.NETHER ? netherPortalRgb() : portalRgb();
	}

	/** ID として読めれば minecraft: を補った形（amplified → minecraft:amplified）、読めなければ null。 */
	public static String normalizePresetId(String text) {
		if (text == null || text.isBlank()) {
			return null;
		}
		Identifier id = Identifier.tryParse(text.trim());
		return id != null ? id.toString() : null;
	}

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
		c.stayLimitExemptAdmins = stayLimitExemptAdmins;
		c.spawnSpreadRadius = spawnSpreadRadius;
		c.announceSeed = announceSeed;
		c.sleepSkipsNight = sleepSkipsNight;
		c.disableJourneyMap = disableJourneyMap;
		c.portalColor = portalColor;
		c.worldName = worldName;
		c.terrainPreset = terrainPreset;
		c.netherEnabled = netherEnabled;
		c.netherDeletionTiming = netherDeletionTiming;
		c.netherEmptyGraceSeconds = netherEmptyGraceSeconds;
		c.netherIntervalMinutes = netherIntervalMinutes;
		c.netherDailyResetTime = netherDailyResetTime;
		c.netherWarningSeconds = netherWarningSeconds;
		c.netherRegenerateImmediately = netherRegenerateImmediately;
		c.netherWorldBorderDiameter = netherWorldBorderDiameter;
		c.netherSpawnSpreadRadius = netherSpawnSpreadRadius;
		c.netherStayLimitMinutes = netherStayLimitMinutes;
		c.netherWorldName = netherWorldName;
		c.netherPortalColor = netherPortalColor;
		return c;
	}
}
