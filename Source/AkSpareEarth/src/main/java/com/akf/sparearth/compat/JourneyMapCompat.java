package com.akf.sparearth.compat;

import com.akf.sparearth.AKSpareEarth;
import com.akf.sparearth.ModConstants;
import com.akf.sparearth.config.ConfigManager;
import journeymap.common.properties.DimensionProperties;
import journeymap.common.properties.PropertiesManager;
import journeymap.common.properties.ServerOption;
import net.fabricmc.loader.api.FabricLoader;

/**
 * JourneyMap 連携（詳細設計 7.10）。任意依存。
 * disableJourneyMap = true なら、JourneyMap のサーバー設定（次元ごとの設定）に
 * 資源ワールドの地図・ミニマップを無効にする値を書き込む。
 * JourneyMap は次元を移るたびにその次元の設定をクライアントへ送るので、本 Mod はサーバー側だけにあればよい。
 * 公開 API ではなく JourneyMap 内部のクラスを使うため、失敗してもログだけ出して続ける。
 */
public final class JourneyMapCompat {
	private static final String MOD_ID = "journeymap";

	private JourneyMapCompat() {
	}

	/** サーバーのスレッドで呼ぶ。JourneyMap が無い、または設定が false なら何もしない。 */
	public static void applyIfEnabled() {
		if (!ConfigManager.get().disableJourneyMap || !FabricLoader.getInstance().isModLoaded(MOD_ID)) {
			return;
		}
		try {
			Impl.disableMapping();
			AKSpareEarth.LOGGER.info("Disabled JourneyMap mapping in {}", ModConstants.RESOURCE_LEVEL.identifier());
		} catch (Throwable t) {
			AKSpareEarth.LOGGER.warn("Failed to disable JourneyMap mapping in the resource world", t);
		}
	}

	/** JourneyMap のクラスを参照するのはここだけ（JourneyMap が無いときに読み込まれないよう分けている）。 */
	private static final class Impl {
		static void disableMapping() {
			DimensionProperties p = PropertiesManager.getInstance().getDimProperties(ModConstants.RESOURCE_LEVEL);
			p.enabled.set(true);  // 全体の設定ではなく、この次元の設定を使わせる
			p.surfaceMapping.set(ServerOption.NONE);
			p.topoMapping.set(ServerOption.NONE);
			p.biomeMapping.set(ServerOption.NONE);
			p.caveMapping.set(ServerOption.NONE);
			p.minimapEnabled.set(false);
			p.save();
		}
	}
}
