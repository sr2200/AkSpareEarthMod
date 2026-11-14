package com.akf.sparearth.client;

import com.akf.sparearth.client.portal.SparePortalClient;
import net.fabricmc.api.ClientModInitializer;

/**
 * クライアントのエントリーポイント。資源ワールドの処理はすべてサーバー側。
 * クライアントでは入場用ポータルの見た目だけを変える（詳細設計 12.1）。設定画面は詳細設計 11.4。
 */
public class AKSpareEarthClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		SparePortalClient.init();
	}
}
