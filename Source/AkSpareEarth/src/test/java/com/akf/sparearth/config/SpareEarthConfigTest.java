package com.akf.sparearth.config;

import com.akf.sparearth.world.ResourceDimension;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

class SpareEarthConfigTest {
	@Test
	void parseColor() {
		assertEquals(0x5DBB3F, SpareEarthConfig.parseColor("#5DBB3F"));
		assertEquals(0x5DBB3F, SpareEarthConfig.parseColor("#5dbb3f"));
		assertEquals(0x5DBB3F, SpareEarthConfig.parseColor("  #5DBB3F  "));
		assertEquals(0, SpareEarthConfig.parseColor("#000000"));
		assertEquals(0xFFFFFF, SpareEarthConfig.parseColor("#FFFFFF"));
		assertEquals(-1, SpareEarthConfig.parseColor(null));
		assertEquals(-1, SpareEarthConfig.parseColor(""));
		assertEquals(-1, SpareEarthConfig.parseColor("5DBB3F"));
		assertEquals(-1, SpareEarthConfig.parseColor("#5DBB3"));
		assertEquals(-1, SpareEarthConfig.parseColor("#5DBB3F0"));
		assertEquals(-1, SpareEarthConfig.parseColor("#GGGGGG"));
		assertEquals(-1, SpareEarthConfig.parseColor("#-12345"));
		assertEquals(-1, SpareEarthConfig.parseColor("#+12345"));
	}

	@Test
	void formatColor() {
		assertEquals("#5DBB3F", SpareEarthConfig.formatColor(0x5DBB3F));
		assertEquals("#000001", SpareEarthConfig.formatColor(1));
		// アルファ値は捨てる
		assertEquals("#123456", SpareEarthConfig.formatColor(0xFF123456));
		assertEquals(0xABCDEF, SpareEarthConfig.parseColor(SpareEarthConfig.formatColor(0xABCDEF)));
	}

	@Test
	void portalRgbFallsBackToDefault() {
		SpareEarthConfig c = new SpareEarthConfig();
		assertEquals(0x5DBB3F, c.portalRgb(ResourceDimension.OVERWORLD));
		assertEquals(0xE0522C, c.portalRgb(ResourceDimension.NETHER));
		assertEquals(0xDCD68C, c.portalRgb(ResourceDimension.END));

		c.portalColor = "#112233";
		c.netherPortalColor = "#445566";
		c.endPortalColor = "#778899";
		assertEquals(0x112233, c.portalRgb(ResourceDimension.OVERWORLD));
		assertEquals(0x445566, c.portalRgb(ResourceDimension.NETHER));
		assertEquals(0x778899, c.portalRgb(ResourceDimension.END));

		c.portalColor = "red";
		c.netherPortalColor = null;
		c.endPortalColor = "#12";
		assertEquals(0x5DBB3F, c.portalRgb(ResourceDimension.OVERWORLD));
		assertEquals(0xE0522C, c.portalRgb(ResourceDimension.NETHER));
		assertEquals(0xDCD68C, c.portalRgb(ResourceDimension.END));
	}

	@Test
	void isValidWorldName() {
		assertTrue(SpareEarthConfig.isValidWorldName("資源ワールド 第 {n} 世代"));
		assertTrue(SpareEarthConfig.isValidWorldName("a"));
		assertTrue(SpareEarthConfig.isValidWorldName("x".repeat(SpareEarthConfig.WORLD_NAME_MAX_LENGTH)));
		// 前後の空白は数えない
		assertTrue(SpareEarthConfig.isValidWorldName("  " + "x".repeat(SpareEarthConfig.WORLD_NAME_MAX_LENGTH) + "  "));
		assertFalse(SpareEarthConfig.isValidWorldName("x".repeat(SpareEarthConfig.WORLD_NAME_MAX_LENGTH + 1)));
		assertFalse(SpareEarthConfig.isValidWorldName(null));
		assertFalse(SpareEarthConfig.isValidWorldName(""));
		assertFalse(SpareEarthConfig.isValidWorldName("   "));
	}

	@Test
	void parseTime() {
		assertEquals(LocalTime.of(4, 0), SpareEarthConfig.parseTime("04:00"));
		assertEquals(LocalTime.of(23, 59), SpareEarthConfig.parseTime(" 23:59 "));
		assertEquals(LocalTime.MIDNIGHT, SpareEarthConfig.parseTime("00:00"));
		assertNull(SpareEarthConfig.parseTime(null));
		assertNull(SpareEarthConfig.parseTime("4:00"));
		assertNull(SpareEarthConfig.parseTime("24:00"));
		assertNull(SpareEarthConfig.parseTime("12:60"));
		assertNull(SpareEarthConfig.parseTime("04:00:00"));
		assertNull(SpareEarthConfig.parseTime("abc"));
	}

	@Test
	void normalizePresetId() {
		assertEquals("minecraft:normal", SpareEarthConfig.normalizePresetId("minecraft:normal"));
		assertEquals("minecraft:amplified", SpareEarthConfig.normalizePresetId("amplified"));
		assertEquals("minecraft:large_biomes", SpareEarthConfig.normalizePresetId("  large_biomes "));
		assertEquals("othermod:islands", SpareEarthConfig.normalizePresetId("othermod:islands"));
		assertNull(SpareEarthConfig.normalizePresetId(null));
		assertNull(SpareEarthConfig.normalizePresetId(""));
		assertNull(SpareEarthConfig.normalizePresetId("   "));
		assertNull(SpareEarthConfig.normalizePresetId("Minecraft:Normal"));
		assertNull(SpareEarthConfig.normalizePresetId("a b"));
	}

	@Test
	void settingsPerDimension() {
		SpareEarthConfig c = new SpareEarthConfig();
		c.deletionTiming = DeletionTiming.MANUAL;
		c.emptyGraceSeconds = 1;
		c.intervalMinutes = 2;
		c.dailyResetTime = "01:00";
		c.warningSeconds = 3;
		c.regenerateImmediately = true;
		c.worldBorderDiameter = 4000;
		c.spawnSpreadRadius = 5;
		c.stayLimitMinutes = 6;
		c.worldName = "W {n}";

		c.netherEnabled = false;
		c.netherDeletionTiming = DeletionTiming.DAILY;
		c.netherEmptyGraceSeconds = 11;
		c.netherIntervalMinutes = 12;
		c.netherDailyResetTime = "02:00";
		c.netherWarningSeconds = 13;
		c.netherRegenerateImmediately = true;
		c.netherWorldBorderDiameter = 5000;
		c.netherSpawnSpreadRadius = 15;
		c.netherStayLimitMinutes = 16;
		c.netherWorldName = "N {n}";

		c.endEnabled = false;
		c.endDeletionTiming = DeletionTiming.INTERVAL;
		c.endEmptyGraceSeconds = 21;
		c.endIntervalMinutes = 22;
		c.endDailyResetTime = "03:00";
		c.endWarningSeconds = 23;
		c.endRegenerateImmediately = true;
		c.endWorldBorderDiameter = 6000;
		c.endSpawnSpreadRadius = 25;
		c.endStayLimitMinutes = 26;
		c.endWorldName = "E {n}";

		assertEquals(new DimensionSettings(true, DeletionTiming.MANUAL, 1, 2, "01:00", 3, true, 4000, 5, 6, "W {n}"),
				c.settings(ResourceDimension.OVERWORLD));
		assertEquals(new DimensionSettings(false, DeletionTiming.DAILY, 11, 12, "02:00", 13, true, 5000, 15, 16, "N {n}"),
				c.settings(ResourceDimension.NETHER));
		assertEquals(new DimensionSettings(false, DeletionTiming.INTERVAL, 21, 22, "03:00", 23, true, 6000, 25, 26, "E {n}"),
				c.settings(ResourceDimension.END));
	}

	@Test
	void overworldIsAlwaysEnabled() {
		SpareEarthConfig c = new SpareEarthConfig();
		c.netherEnabled = false;
		c.endEnabled = false;
		assertTrue(c.settings(ResourceDimension.OVERWORLD).enabled());
	}

	/** copy() にフィールドの写し忘れが無いか（項目を足したときに copy() を直し忘れると落ちる）。 */
	@Test
	void copyCopiesEveryField() throws Exception {
		SpareEarthConfig original = new SpareEarthConfig();
		SpareEarthConfig defaults = new SpareEarthConfig();
		for (Field f : SpareEarthConfig.class.getDeclaredFields()) {
			if (Modifier.isStatic(f.getModifiers())) {
				continue;
			}
			Class<?> t = f.getType();
			if (t == int.class) {
				f.setInt(original, f.getInt(defaults) + 7);
			} else if (t == boolean.class) {
				f.setBoolean(original, !f.getBoolean(defaults));
			} else if (t == String.class) {
				f.set(original, "changed-" + f.getName());
			} else if (t == DeletionTiming.class) {
				DeletionTiming d = (DeletionTiming) f.get(defaults);
				f.set(original, DeletionTiming.values()[(d.ordinal() + 1) % DeletionTiming.values().length]);
			} else if (t == java.util.List.class) {
				f.set(original, java.util.List.of("changed-" + f.getName()));
			} else {
				fail("テストが知らない型の項目: " + f.getName() + " (" + t + ")");
			}
		}

		SpareEarthConfig copy = original.copy();
		assertNotSame(original, copy);
		for (Field f : SpareEarthConfig.class.getDeclaredFields()) {
			if (Modifier.isStatic(f.getModifiers())) {
				continue;
			}
			assertEquals(f.get(original), f.get(copy), "copy() で写していない項目: " + f.getName());
		}
	}

	@Test
	void defaultsAreValid() {
		assertTrue(SpareEarthConfig.parseColor(SpareEarthConfig.DEFAULT_PORTAL_COLOR) >= 0);
		assertTrue(SpareEarthConfig.parseColor(SpareEarthConfig.DEFAULT_NETHER_PORTAL_COLOR) >= 0);
		assertTrue(SpareEarthConfig.parseColor(SpareEarthConfig.DEFAULT_END_PORTAL_COLOR) >= 0);
		assertTrue(SpareEarthConfig.isValidWorldName(SpareEarthConfig.DEFAULT_WORLD_NAME));
		assertTrue(SpareEarthConfig.isValidWorldName(SpareEarthConfig.DEFAULT_NETHER_WORLD_NAME));
		assertTrue(SpareEarthConfig.isValidWorldName(SpareEarthConfig.DEFAULT_END_WORLD_NAME));
		assertEquals(SpareEarthConfig.DEFAULT_TERRAIN_PRESET,
				SpareEarthConfig.normalizePresetId(SpareEarthConfig.DEFAULT_TERRAIN_PRESET));
		assertTrue(new SpareEarthConfig().endWorldBorderDiameter >= SpareEarthConfig.MIN_END_WORLD_BORDER_DIAMETER);
	}
}
