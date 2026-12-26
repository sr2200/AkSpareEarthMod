package com.akf.sparearth.api;

/** 資源ワールドの種類。世代・寿命・滞在時間は種類ごとに別に管理する。 */
public enum ResourceWorldKind {
	/** 資源ワールド（ak_spare_earth:resource）。 */
	OVERWORLD,
	/** 資源ネザー（ak_spare_earth:resource_nether）。 */
	NETHER,
	/** 資源エンド（ak_spare_earth:resource_end）。 */
	END
}
