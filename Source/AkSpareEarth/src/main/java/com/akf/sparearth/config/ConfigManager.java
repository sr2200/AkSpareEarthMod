package com.akf.sparearth.config;

import com.akf.sparearth.AKSpareEarth;
import com.akf.sparearth.ModConstants;
import com.akf.sparearth.world.WorldTheme;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** 設定ファイル config/ak_spare_earth.json の読み書きと値のチェック（詳細設計 11章）。 */
public final class ConfigManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	private static volatile SpareEarthConfig current = new SpareEarthConfig();

	private ConfigManager() {
	}

	public static SpareEarthConfig get() {
		return current;
	}

	public static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve(ModConstants.MOD_ID + ".json");
	}

	/**
	 * 設定ファイルを読み込む。無ければデフォルト値で作る。
	 * 足りない項目があればデフォルト値で埋めて書き直す。
	 *
	 * @return 読み込めたら true。ファイルが壊れていてデフォルト値を使った場合は false
	 */
	public static synchronized boolean load() {
		return load(path());
	}

	/** load() の読み込み先を指定する版（単体テスト用）。 */
	static synchronized boolean load(Path path) {
		if (!Files.exists(path)) {
			current = new SpareEarthConfig();
			save(current, path);
			AKSpareEarth.LOGGER.info("Created default config: {}", path);
			return true;
		}

		JsonObject json;
		try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			// JsonParser.parseReader は lenient で読む（コメントを許す）
			JsonElement element = JsonParser.parseReader(reader);
			if (!element.isJsonObject()) {
				throw new IllegalStateException("root is not a JSON object");
			}
			json = element.getAsJsonObject();
		} catch (Exception e) {
			AKSpareEarth.LOGGER.warn("Failed to read config {}. Using default values. ({})", path, e.toString());
			current = new SpareEarthConfig();
			return false;
		}

		SpareEarthConfig loaded = new SpareEarthConfig();
		boolean rewrite = false;
		for (Field field : SpareEarthConfig.class.getDeclaredFields()) {
			if (Modifier.isStatic(field.getModifiers())) {
				continue;
			}
			JsonElement value = json.get(field.getName());
			if (value == null) {
				rewrite = true;  // 足りない項目はデフォルト値のまま、あとで書き足す
				continue;
			}
			try {
				Object parsed = GSON.fromJson(value, field.getGenericType());
				if (parsed == null) {
					AKSpareEarth.LOGGER.warn("Config '{}' has an invalid value: {}. Using default.", field.getName(), value);
					continue;
				}
				field.set(loaded, parsed);
			} catch (Exception e) {
				AKSpareEarth.LOGGER.warn("Config '{}' has an invalid value: {}. Using default.", field.getName(), value);
			}
		}

		validate(loaded);
		current = loaded;
		if (rewrite) {
			save(loaded, path);
		}
		return true;
	}

	/** 設定を書き込んで、今の設定にする（設定画面から使う）。 */
	public static synchronized void saveAndApply(SpareEarthConfig config) {
		SpareEarthConfig copy = config.copy();
		validate(copy);
		current = copy;
		save(copy, path());
	}

	private static void save(SpareEarthConfig config, Path path) {
		try {
			Files.createDirectories(path.getParent());
			try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
				GSON.toJson(config, writer);
			}
		} catch (IOException e) {
			AKSpareEarth.LOGGER.error("Failed to write config {}", path, e);
		}
	}

	/** 範囲外の値をデフォルト値に戻す（詳細設計 11.2）。 */
	static void validate(SpareEarthConfig c) {
		SpareEarthConfig d = new SpareEarthConfig();
		if (c.deletionTiming == null) {
			warn("deletionTiming", null);
			c.deletionTiming = d.deletionTiming;
		}
		c.emptyGraceSeconds = range("emptyGraceSeconds", c.emptyGraceSeconds, 0, 3600, d.emptyGraceSeconds);
		c.intervalMinutes = range("intervalMinutes", c.intervalMinutes, 5, 525600, d.intervalMinutes);
		c.dailyResetTime = time("dailyResetTime", c.dailyResetTime, d.dailyResetTime);
		c.warningSeconds = range("warningSeconds", c.warningSeconds, 0, 3600, d.warningSeconds);
		c.worldBorderDiameter = range("worldBorderDiameter", c.worldBorderDiameter, 1000, 59999968, d.worldBorderDiameter);
		c.enterPermissionLevel = range("enterPermissionLevel", c.enterPermissionLevel, 0, 4, d.enterPermissionLevel);
		c.enterCooldownSeconds = range("enterCooldownSeconds", c.enterCooldownSeconds, 0, 86400, d.enterCooldownSeconds);
		c.stayLimitMinutes = range("stayLimitMinutes", c.stayLimitMinutes, 0, 1440, d.stayLimitMinutes);
		c.stayRecoveryPercent = range("stayRecoveryPercent", c.stayRecoveryPercent, 0, 10000, d.stayRecoveryPercent);
		c.spawnSpreadRadius = range("spawnSpreadRadius", c.spawnSpreadRadius, 0, 10000, d.spawnSpreadRadius);
		c.portalColor = color("portalColor", c.portalColor, d.portalColor);
		c.worldName = name("worldName", c.worldName, d.worldName);
		// ID の形だけ確かめる。プリセットがあるか・使えるかは、レジストリが要るので作るときに確かめる（TerrainPresets）
		String preset = SpareEarthConfig.normalizePresetId(c.terrainPreset);
		if (preset == null) {
			warn("terrainPreset", c.terrainPreset);
			preset = d.terrainPreset;
		}
		c.terrainPreset = preset;
		c.themeChancePercent = range("themeChancePercent", c.themeChancePercent, 0, 100, d.themeChancePercent);
		c.themes = themes(c.themes);

		// 資源ネザー（範囲は資源ワールドの同じ項目と同じ）
		if (c.netherDeletionTiming == null) {
			warn("netherDeletionTiming", null);
			c.netherDeletionTiming = d.netherDeletionTiming;
		}
		c.netherEmptyGraceSeconds = range("netherEmptyGraceSeconds", c.netherEmptyGraceSeconds, 0, 3600, d.netherEmptyGraceSeconds);
		c.netherIntervalMinutes = range("netherIntervalMinutes", c.netherIntervalMinutes, 5, 525600, d.netherIntervalMinutes);
		c.netherDailyResetTime = time("netherDailyResetTime", c.netherDailyResetTime, d.netherDailyResetTime);
		c.netherWarningSeconds = range("netherWarningSeconds", c.netherWarningSeconds, 0, 3600, d.netherWarningSeconds);
		c.netherWorldBorderDiameter = range("netherWorldBorderDiameter", c.netherWorldBorderDiameter, 1000, 59999968,
				d.netherWorldBorderDiameter);
		c.netherSpawnSpreadRadius = range("netherSpawnSpreadRadius", c.netherSpawnSpreadRadius, 0, 10000, d.netherSpawnSpreadRadius);
		c.netherStayLimitMinutes = range("netherStayLimitMinutes", c.netherStayLimitMinutes, 0, 1440, d.netherStayLimitMinutes);
		c.netherWorldName = name("netherWorldName", c.netherWorldName, d.netherWorldName);
		c.netherPortalColor = color("netherPortalColor", c.netherPortalColor, d.netherPortalColor);

		// 資源エンド（範囲は資源ワールドの同じ項目と同じ。ワールドボーダーだけ、出現位置の外側の島が入るように下限を上げる）
		if (c.endDeletionTiming == null) {
			warn("endDeletionTiming", null);
			c.endDeletionTiming = d.endDeletionTiming;
		}
		c.endEmptyGraceSeconds = range("endEmptyGraceSeconds", c.endEmptyGraceSeconds, 0, 3600, d.endEmptyGraceSeconds);
		c.endIntervalMinutes = range("endIntervalMinutes", c.endIntervalMinutes, 5, 525600, d.endIntervalMinutes);
		c.endDailyResetTime = time("endDailyResetTime", c.endDailyResetTime, d.endDailyResetTime);
		c.endWarningSeconds = range("endWarningSeconds", c.endWarningSeconds, 0, 3600, d.endWarningSeconds);
		c.endWorldBorderDiameter = range("endWorldBorderDiameter", c.endWorldBorderDiameter,
				SpareEarthConfig.MIN_END_WORLD_BORDER_DIAMETER, 59999968, d.endWorldBorderDiameter);
		c.endSpawnSpreadRadius = range("endSpawnSpreadRadius", c.endSpawnSpreadRadius, 0, 10000, d.endSpawnSpreadRadius);
		c.endStayLimitMinutes = range("endStayLimitMinutes", c.endStayLimitMinutes, 0, 1440, d.endStayLimitMinutes);
		c.endWorldName = name("endWorldName", c.endWorldName, d.endWorldName);
		c.endPortalColor = color("endPortalColor", c.endPortalColor, d.endPortalColor);
	}

	/** 知らないテーマの名前を外す。空ならどのテーマも付かない。 */
	private static List<String> themes(List<String> values) {
		List<String> valid = new ArrayList<>();
		for (String value : values) {
			WorldTheme theme = WorldTheme.byId(value);
			if (theme == null || theme == WorldTheme.NORMAL) {
				AKSpareEarth.LOGGER.warn("Config 'themes' has an unknown theme: {}. Ignored.", value);
			} else if (!valid.contains(theme.id())) {
				valid.add(theme.id());
			}
		}
		return valid;
	}

	private static String time(String key, String value, String def) {
		if (SpareEarthConfig.parseTime(value) == null) {
			warn(key, value);
			return def;
		}
		return value.trim();
	}

	private static String color(String key, String value, String def) {
		if (SpareEarthConfig.parseColor(value) < 0) {
			warn(key, value);
			return def;
		}
		return value.trim().toUpperCase(java.util.Locale.ROOT);
	}

	private static String name(String key, String value, String def) {
		if (!SpareEarthConfig.isValidWorldName(value)) {
			warn(key, value);
			return def;
		}
		return value.trim();
	}

	private static int range(String key, int value, int min, int max, int def) {
		if (value < min || value > max) {
			warn(key, value);
			return def;
		}
		return value;
	}

	private static void warn(String key, Object value) {
		AKSpareEarth.LOGGER.warn("Config '{}' is out of range: {}. Using default.", key, value);
	}
}
