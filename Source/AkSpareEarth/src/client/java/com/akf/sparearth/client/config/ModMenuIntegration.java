package com.akf.sparearth.client.config;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Mod Menu から設定画面を開く（詳細設計 11.4）。
 * modmenu エントリーポイントは Mod Menu からしか呼ばれないので、Mod Menu が無ければ読み込まれない。
 * YACL のクラスはここでは import しない（YACL が無い環境でクラスの読み込みに失敗しないようにするため）。
 */
public class ModMenuIntegration implements ModMenuApi {
	private static final String YACL_ID = "yet_another_config_lib_v3";

	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		if (!FabricLoader.getInstance().isModLoaded(YACL_ID)) {
			return parent -> null;  // 設定ボタンを出さない
		}
		return SpareEarthConfigScreen::create;
	}
}
