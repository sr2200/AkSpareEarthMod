package com.akf.sparearth.world;

import com.akf.sparearth.config.SpareEarthConfig;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.random.RandomGenerator;

/**
 * 世代のテーマ（基本設計 4.5）。資源ワールドの世代ごとに 1 つ決まる。
 * 名前（id）は設定・保存・公開 API に出るので、変えない。
 */
public enum WorldTheme {
	/** 平常。 */
	NORMAL(null),
	/** 険しい山（アンプリファイド）。 */
	RUGGED("minecraft:amplified"),
	/** 広い大地（大きなバイオーム）。 */
	VAST("minecraft:large_biomes"),
	/** 遺跡（構造物が多い。DenseStructures）。 */
	RUINS(null),
	/** 鉱脈（石炭・鉄・銅・金の鉱石が多い。RichOres）。 */
	VEINS(null),
	/** 宝石（ダイヤモンド・エメラルド・ラピスラズリ・レッドストーンの鉱石が多い。RichOres）。 */
	GEMS(null);

	/** 使う地形タイプ。null なら設定 terrainPreset のまま。 */
	private final @Nullable String terrain;

	WorldTheme(@Nullable String terrain) {
		this.terrain = terrain;
	}

	public @Nullable String terrain() {
		return terrain;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	/** 名前からテーマ。知らない名前なら null。 */
	public static @Nullable WorldTheme byId(@Nullable String id) {
		if (id != null) {
			for (WorldTheme t : values()) {
				if (t.id().equals(id.trim().toLowerCase(Locale.ROOT))) {
					return t;
				}
			}
		}
		return null;
	}

	/**
	 * 次の世代のテーマを選ぶ。themeChancePercent の確率で themes から同じ確率で 1 つ、外れたら平常。
	 * 設定で標準以外の地形を選んでいるときは、地形を変えるテーマは選ばない。
	 */
	public static WorldTheme pick(SpareEarthConfig config, RandomGenerator random) {
		boolean standard = SpareEarthConfig.DEFAULT_TERRAIN_PRESET.equals(config.terrainPreset);
		List<WorldTheme> choices = new ArrayList<>();
		for (String id : config.themes) {
			WorldTheme theme = byId(id);
			if (theme != null && theme != NORMAL && (theme.terrain == null || standard) && !choices.contains(theme)) {
				choices.add(theme);
			}
		}
		if (choices.isEmpty() || random.nextInt(100) >= config.themeChancePercent) {
			return NORMAL;
		}
		return choices.get(random.nextInt(choices.size()));
	}
}
