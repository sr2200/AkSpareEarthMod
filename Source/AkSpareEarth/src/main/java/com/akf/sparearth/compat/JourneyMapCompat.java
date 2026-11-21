package com.akf.sparearth.compat;

import com.akf.sparearth.AKSpareEarth;
import com.akf.sparearth.world.ResourceDimension;
import com.akf.sparearth.config.ConfigManager;
import journeymap.api.services.Services;
import journeymap.common.properties.DimensionProperties;
import journeymap.common.properties.PropertiesManager;
import journeymap.common.properties.ServerOption;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * JourneyMap 連携（詳細設計 7.10）。任意依存。
 * disableJourneyMap = true なら、JourneyMap のサーバー設定（次元ごとの設定）に
 * 資源ワールド・資源ネザーの地図・ミニマップを無効にする値を書き込む。
 * JourneyMap は次元を移るたびにその次元の設定をクライアントへ送るので、本 Mod はサーバー側だけにあればよい。
 * 公開 API ではなく JourneyMap 内部のクラスを使うため、失敗してもログだけ出して続ける。
 * <p>
 * JourneyMap がサーバーを受け取る前（JourneyMap の SERVER_STARTED より前）に設定を読みに行くと、
 * JourneyMap の設定がサーバー無しの壊れた状態で作られ、プレイヤーがワールドに入れなくなる。
 * そのため、書き込みは「予約」だけしておき、毎 tick、JourneyMap の準備ができたのを確かめてから行う。
 */
public final class JourneyMapCompat {
	private static final String MOD_ID = "journeymap";
	/** 準備ができるのを待つ最大 tick（1 分）。過ぎたらあきらめてログを出す。 */
	private static final int MAX_WAIT_TICKS = 20 * 60;

	private static boolean pending;
	private static int waitedTicks;

	private JourneyMapCompat() {
	}

	/** 書き込みを予約する（サーバー起動時・設定を true に変えたとき）。JourneyMap が無い、または設定が false なら何もしない。 */
	public static void requestApply() {
		if (!ConfigManager.get().disableJourneyMap || !FabricLoader.getInstance().isModLoaded(MOD_ID)) {
			return;
		}
		pending = true;
		waitedTicks = 0;
	}

	/** サーバーの停止時。予約を取り消す。 */
	public static void reset() {
		pending = false;
		waitedTicks = 0;
	}

	/** END_SERVER_TICK。予約があり、JourneyMap の準備ができていれば書き込む。 */
	public static void tick() {
		if (!pending) {
			return;
		}
		try {
			if (!Impl.isReady()) {
				if (++waitedTicks >= MAX_WAIT_TICKS) {
					pending = false;
					AKSpareEarth.LOGGER.warn("JourneyMap did not become ready. Skipped disabling mapping in the resource world.");
				}
				return;
			}
			pending = false;
			for (ResourceDimension d : ResourceDimension.values()) {
				Impl.disableMapping(d.key());
				AKSpareEarth.LOGGER.info("Disabled JourneyMap mapping in {}", d.key().identifier());
			}
		} catch (Throwable t) {
			pending = false;
			AKSpareEarth.LOGGER.warn("Failed to disable JourneyMap mapping in the resource world", t);
		}
	}

	/** JourneyMap のクラスを参照するのはここだけ（JourneyMap が無いときに読み込まれないよう分けている）。 */
	private static final class Impl {
		/** JourneyMap がサーバーを受け取ったか（JourneyMap の SERVER_STARTED が済んだか）。 */
		static boolean isReady() {
			return Services.COMMON_SERVICE != null && Services.COMMON_SERVICE.getServer() != null;
		}

		static void disableMapping(ResourceKey<Level> key) {
			DimensionProperties p = PropertiesManager.getInstance().getDimProperties(key);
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
