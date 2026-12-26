package com.akf.sparearth.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ConfigManagerTest {
	@TempDir
	Path dir;

	@AfterEach
	void restoreDefaults() {
		ConfigManager.load(dir.resolve("restore").resolve("none.json"));
	}

	private Path write(String json) throws IOException {
		Path path = dir.resolve("ak_spare_earth.json");
		Files.writeString(path, json, StandardCharsets.UTF_8);
		return path;
	}

	private static JsonObject read(Path path) throws IOException {
		return JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
	}

	// ---- validate（詳細設計 11.2） ----

	@Test
	void defaultsPassValidation() throws Exception {
		SpareEarthConfig c = new SpareEarthConfig();
		ConfigManager.validate(c);
		SpareEarthConfig d = new SpareEarthConfig();
		for (Field f : SpareEarthConfig.class.getDeclaredFields()) {
			if (!Modifier.isStatic(f.getModifiers())) {
				assertEquals(f.get(d), f.get(c), f.getName());
			}
		}
	}

	@Test
	void outOfRangeValuesBecomeDefaults() {
		SpareEarthConfig c = new SpareEarthConfig();
		c.emptyGraceSeconds = -1;
		c.intervalMinutes = 4;
		c.warningSeconds = 3601;
		c.worldBorderDiameter = 999;
		c.enterPermissionLevel = 5;
		c.enterCooldownSeconds = 86401;
		c.stayLimitMinutes = 1441;
		c.spawnSpreadRadius = 10001;
		c.netherEmptyGraceSeconds = 3601;
		c.netherIntervalMinutes = 525601;
		c.netherWarningSeconds = -5;
		c.netherWorldBorderDiameter = 59999969;
		c.netherSpawnSpreadRadius = -1;
		c.netherStayLimitMinutes = -1;
		c.endEmptyGraceSeconds = -1;
		c.endIntervalMinutes = 0;
		c.endWarningSeconds = 99999;
		c.endWorldBorderDiameter = SpareEarthConfig.MIN_END_WORLD_BORDER_DIAMETER - 1;
		c.endSpawnSpreadRadius = 10001;
		c.endStayLimitMinutes = 1441;
		ConfigManager.validate(c);

		SpareEarthConfig d = new SpareEarthConfig();
		assertEquals(d.emptyGraceSeconds, c.emptyGraceSeconds);
		assertEquals(d.intervalMinutes, c.intervalMinutes);
		assertEquals(d.warningSeconds, c.warningSeconds);
		assertEquals(d.worldBorderDiameter, c.worldBorderDiameter);
		assertEquals(d.enterPermissionLevel, c.enterPermissionLevel);
		assertEquals(d.enterCooldownSeconds, c.enterCooldownSeconds);
		assertEquals(d.stayLimitMinutes, c.stayLimitMinutes);
		assertEquals(d.spawnSpreadRadius, c.spawnSpreadRadius);
		assertEquals(d.netherEmptyGraceSeconds, c.netherEmptyGraceSeconds);
		assertEquals(d.netherIntervalMinutes, c.netherIntervalMinutes);
		assertEquals(d.netherWarningSeconds, c.netherWarningSeconds);
		assertEquals(d.netherWorldBorderDiameter, c.netherWorldBorderDiameter);
		assertEquals(d.netherSpawnSpreadRadius, c.netherSpawnSpreadRadius);
		assertEquals(d.netherStayLimitMinutes, c.netherStayLimitMinutes);
		assertEquals(d.endEmptyGraceSeconds, c.endEmptyGraceSeconds);
		assertEquals(d.endIntervalMinutes, c.endIntervalMinutes);
		assertEquals(d.endWarningSeconds, c.endWarningSeconds);
		assertEquals(d.endWorldBorderDiameter, c.endWorldBorderDiameter);
		assertEquals(d.endSpawnSpreadRadius, c.endSpawnSpreadRadius);
		assertEquals(d.endStayLimitMinutes, c.endStayLimitMinutes);
	}

	@Test
	void boundaryValuesAreKept() {
		SpareEarthConfig c = new SpareEarthConfig();
		c.emptyGraceSeconds = 0;
		c.intervalMinutes = 5;
		c.warningSeconds = 3600;
		c.worldBorderDiameter = 1000;
		c.enterPermissionLevel = 4;
		c.enterCooldownSeconds = 86400;
		c.stayLimitMinutes = 0;
		c.spawnSpreadRadius = 10000;
		c.netherIntervalMinutes = 525600;
		c.netherWorldBorderDiameter = 59999968;
		c.netherStayLimitMinutes = 1440;
		c.endWorldBorderDiameter = SpareEarthConfig.MIN_END_WORLD_BORDER_DIAMETER;
		c.endSpawnSpreadRadius = 0;
		ConfigManager.validate(c);

		assertEquals(0, c.emptyGraceSeconds);
		assertEquals(5, c.intervalMinutes);
		assertEquals(3600, c.warningSeconds);
		assertEquals(1000, c.worldBorderDiameter);
		assertEquals(4, c.enterPermissionLevel);
		assertEquals(86400, c.enterCooldownSeconds);
		assertEquals(0, c.stayLimitMinutes);
		assertEquals(10000, c.spawnSpreadRadius);
		assertEquals(525600, c.netherIntervalMinutes);
		assertEquals(59999968, c.netherWorldBorderDiameter);
		assertEquals(1440, c.netherStayLimitMinutes);
		assertEquals(SpareEarthConfig.MIN_END_WORLD_BORDER_DIAMETER, c.endWorldBorderDiameter);
		assertEquals(0, c.endSpawnSpreadRadius);
	}

	@Test
	void stringValuesAreCheckedAndNormalized() {
		SpareEarthConfig c = new SpareEarthConfig();
		c.dailyResetTime = " 05:30 ";
		c.netherDailyResetTime = "25:00";
		c.endDailyResetTime = null;
		c.portalColor = " #abcdef ";
		c.netherPortalColor = "blue";
		c.endPortalColor = null;
		c.worldName = "  名前 {n}  ";
		c.netherWorldName = "   ";
		c.endWorldName = "x".repeat(SpareEarthConfig.WORLD_NAME_MAX_LENGTH + 1);
		c.terrainPreset = " amplified ";
		ConfigManager.validate(c);

		SpareEarthConfig d = new SpareEarthConfig();
		assertEquals("05:30", c.dailyResetTime);
		assertEquals(d.netherDailyResetTime, c.netherDailyResetTime);
		assertEquals(d.endDailyResetTime, c.endDailyResetTime);
		assertEquals("#ABCDEF", c.portalColor);
		assertEquals(d.netherPortalColor, c.netherPortalColor);
		assertEquals(d.endPortalColor, c.endPortalColor);
		assertEquals("名前 {n}", c.worldName);
		assertEquals(d.netherWorldName, c.netherWorldName);
		assertEquals(d.endWorldName, c.endWorldName);
		assertEquals("minecraft:amplified", c.terrainPreset);

		c.themes = java.util.List.of("Ruins", "no_such_theme", "ruins", "normal");
		c.themeChancePercent = 101;
		ConfigManager.validate(c);
		assertEquals(java.util.List.of("ruins"), c.themes);
		assertEquals(50, c.themeChancePercent);
	}

	@Test
	void invalidTerrainPresetBecomesDefault() {
		SpareEarthConfig c = new SpareEarthConfig();
		c.terrainPreset = "Not Valid";
		ConfigManager.validate(c);
		assertEquals(SpareEarthConfig.DEFAULT_TERRAIN_PRESET, c.terrainPreset);

		c.terrainPreset = null;
		ConfigManager.validate(c);
		assertEquals(SpareEarthConfig.DEFAULT_TERRAIN_PRESET, c.terrainPreset);
	}

	@Test
	void nullDeletionTimingBecomesDefault() {
		SpareEarthConfig c = new SpareEarthConfig();
		c.deletionTiming = null;
		c.netherDeletionTiming = null;
		c.endDeletionTiming = null;
		ConfigManager.validate(c);
		assertEquals(DeletionTiming.INTERVAL, c.deletionTiming);
		assertEquals(DeletionTiming.INTERVAL, c.netherDeletionTiming);
		assertEquals(DeletionTiming.INTERVAL, c.endDeletionTiming);
	}

	// ---- load ----

	@Test
	void missingFileCreatesDefaults() throws IOException {
		Path path = dir.resolve("sub").resolve("ak_spare_earth.json");
		assertTrue(ConfigManager.load(path));
		assertTrue(Files.exists(path), "デフォルト値で作る");
		JsonObject json = read(path);
		assertEquals("INTERVAL", json.get("deletionTiming").getAsString());
		assertEquals(90, json.get("stayLimitMinutes").getAsInt());
		assertEquals(SpareEarthConfig.DEFAULT_WORLD_NAME, json.get("worldName").getAsString(), "日本語をエスケープしない");
		assertEquals(90, ConfigManager.get().stayLimitMinutes);
	}

	@Test
	void readsValuesAndFillsMissingKeys() throws IOException {
		Path path = write("""
				{
				  // コメントを書いてもよい
				  "deletionTiming": "DAILY",
				  "dailyResetTime": "06:15",
				  "stayLimitMinutes": 30,
				  "netherEnabled": false,
				  "endPortalColor": "#a1b2c3"
				}
				""");
		assertTrue(ConfigManager.load(path));

		SpareEarthConfig c = ConfigManager.get();
		assertEquals(DeletionTiming.DAILY, c.deletionTiming);
		assertEquals("06:15", c.dailyResetTime);
		assertEquals(30, c.stayLimitMinutes);
		assertFalse(c.netherEnabled);
		assertEquals("#A1B2C3", c.endPortalColor);
		assertEquals(60, c.emptyGraceSeconds, "書いていない項目はデフォルト値");

		// 足りない項目を書き足す（書いてあった値はそのまま）
		JsonObject json = read(path);
		for (Field f : SpareEarthConfig.class.getDeclaredFields()) {
			if (!Modifier.isStatic(f.getModifiers())) {
				assertTrue(json.has(f.getName()), "書き足していない項目: " + f.getName());
			}
		}
		assertEquals("DAILY", json.get("deletionTiming").getAsString());
		assertEquals(30, json.get("stayLimitMinutes").getAsInt());
	}

	@Test
	void doesNotRewriteCompleteFile() throws IOException {
		Path path = dir.resolve("full.json");
		assertTrue(ConfigManager.load(path));
		String before = "// 手で書いたコメント\n" + Files.readString(path, StandardCharsets.UTF_8);
		Files.writeString(path, before, StandardCharsets.UTF_8);
		assertTrue(ConfigManager.load(path));
		assertEquals(before, Files.readString(path, StandardCharsets.UTF_8), "項目がそろっていれば書き直さない");
	}

	@Test
	void invalidValuesUseDefaults() throws IOException {
		Path path = write("""
				{
				  "deletionTiming": "SOMETIMES",
				  "emptyGraceSeconds": "abc",
				  "stayLimitMinutes": 99999,
				  "intervalMinutes": 10,
				  "worldName": null
				}
				""");
		assertTrue(ConfigManager.load(path));
		SpareEarthConfig c = ConfigManager.get();
		SpareEarthConfig d = new SpareEarthConfig();
		assertEquals(d.deletionTiming, c.deletionTiming);
		assertEquals(d.emptyGraceSeconds, c.emptyGraceSeconds);
		assertEquals(d.stayLimitMinutes, c.stayLimitMinutes);
		assertEquals(d.worldName, c.worldName);
		assertEquals(10, c.intervalMinutes, "ほかの項目は読む");
	}

	@Test
	void brokenFileUsesDefaultsWithoutOverwriting() throws IOException {
		String broken = "{ \"stayLimitMinutes\": 30, ";
		Path path = write(broken);
		assertFalse(ConfigManager.load(path));
		assertEquals(90, ConfigManager.get().stayLimitMinutes);
		assertEquals(broken, Files.readString(path, StandardCharsets.UTF_8), "壊れたファイルは書き換えない");

		Path array = write("[1, 2]");
		assertFalse(ConfigManager.load(array));
	}
}
