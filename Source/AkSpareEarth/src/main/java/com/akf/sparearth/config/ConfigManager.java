package com.akf.sparearth.config;

import com.akf.sparearth.AKSpareEarth;
import com.akf.sparearth.ModConstants;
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
		Path path = path();
		if (!Files.exists(path)) {
			current = new SpareEarthConfig();
			save(current);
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
			save(loaded);
		}
		return true;
	}

	/** 設定を書き込んで、今の設定にする（設定画面から使う）。 */
	public static synchronized void saveAndApply(SpareEarthConfig config) {
		SpareEarthConfig copy = config.copy();
		validate(copy);
		current = copy;
		save(copy);
	}

	private static void save(SpareEarthConfig config) {
		Path path = path();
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
		if (SpareEarthConfig.parseTime(c.dailyResetTime) == null) {
			warn("dailyResetTime", c.dailyResetTime);
			c.dailyResetTime = d.dailyResetTime;
		}
		c.warningSeconds = range("warningSeconds", c.warningSeconds, 0, 3600, d.warningSeconds);
		c.worldBorderDiameter = range("worldBorderDiameter", c.worldBorderDiameter, 1000, 59999968, d.worldBorderDiameter);
		c.enterPermissionLevel = range("enterPermissionLevel", c.enterPermissionLevel, 0, 4, d.enterPermissionLevel);
		c.enterCooldownSeconds = range("enterCooldownSeconds", c.enterCooldownSeconds, 0, 86400, d.enterCooldownSeconds);
		c.stayLimitMinutes = range("stayLimitMinutes", c.stayLimitMinutes, 0, 1440, d.stayLimitMinutes);
		c.spawnSpreadRadius = range("spawnSpreadRadius", c.spawnSpreadRadius, 0, 10000, d.spawnSpreadRadius);
		if (SpareEarthConfig.parseColor(c.portalColor) < 0) {
			warn("portalColor", c.portalColor);
			c.portalColor = d.portalColor;
		} else {
			c.portalColor = c.portalColor.trim().toUpperCase(java.util.Locale.ROOT);
		}
		if (!SpareEarthConfig.isValidWorldName(c.worldName)) {
			warn("worldName", c.worldName);
			c.worldName = d.worldName;
		} else {
			c.worldName = c.worldName.trim();
		}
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
