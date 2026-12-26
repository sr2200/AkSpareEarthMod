package com.akf.sparearth.api;

/** {@link SpareEarthApi#enter} の結果。あとの版で増えることがあるので、ENTERED 以外はすべて失敗として扱う。 */
public enum ResourceEntryResult {
	/** 入った。 */
	ENTERED,
	/** もう資源ワールドの中にいる。 */
	ALREADY_INSIDE,
	/** 前の入場の準備中。 */
	PREPARING,
	/** 消える前の予告中・削除中。 */
	CLOSED,
	/** 設定で使えない。 */
	DISABLED,
	COOLDOWN,
	/** この世代の滞在時間を使い切った。 */
	STAY_USED_UP,
	/** 生成の失敗、待っている間のログオフなど。 */
	FAILED
}
