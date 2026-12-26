package com.akf.sparearth.world;

import com.akf.sparearth.config.SpareEarthConfig;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** 世代のテーマの選び方（基本設計 4.5）。 */
class WorldThemeTest {
	private static Map<WorldTheme, Integer> pick(SpareEarthConfig config) {
		Map<WorldTheme, Integer> counts = new EnumMap<>(WorldTheme.class);
		Random random = new Random(1);
		for (int i = 0; i < 3000; i++) {
			counts.merge(WorldTheme.pick(config, random), 1, Integer::sum);
		}
		return counts;
	}

	@Test
	void halfOrdinaryAndTheRestEven() {
		Map<WorldTheme, Integer> counts = pick(new SpareEarthConfig());
		assertEquals(1500, counts.get(WorldTheme.NORMAL), 120);
		for (WorldTheme t : WorldTheme.values()) {
			if (t != WorldTheme.NORMAL) {
				assertEquals(300, counts.get(t), 70, t.id());
			}
		}
	}

	@Test
	void chanceAndList() {
		SpareEarthConfig c = new SpareEarthConfig();
		c.themeChancePercent = 0;
		assertEquals(Map.of(WorldTheme.NORMAL, 3000), pick(c));
		c.themeChancePercent = 100;
		c.themes = List.of("vast");
		assertEquals(Map.of(WorldTheme.VAST, 3000), pick(c));
		c.themes = List.of();
		assertEquals(Map.of(WorldTheme.NORMAL, 3000), pick(c));
	}

	@Test
	void ownTerrainIsKept() {
		SpareEarthConfig c = new SpareEarthConfig();
		c.themeChancePercent = 100;
		c.terrainPreset = "minecraft:amplified";
		assertEquals(java.util.Set.of(WorldTheme.RUINS, WorldTheme.VEINS, WorldTheme.GEMS), pick(c).keySet());
	}

	@Test
	void idsKeepSaveAndApiCompatibility() {
		assertEquals("normal", WorldTheme.NORMAL.id());
		assertEquals("rugged", WorldTheme.RUGGED.id());
		assertEquals("vast", WorldTheme.VAST.id());
		assertEquals("ruins", WorldTheme.RUINS.id());
		assertEquals("veins", WorldTheme.VEINS.id());
		assertEquals("gems", WorldTheme.GEMS.id());
		assertEquals(WorldTheme.RUINS, WorldTheme.byId(" Ruins "));
		assertNull(WorldTheme.byId("no_such_theme"));
		assertNull(WorldTheme.byId(null));
	}
}
