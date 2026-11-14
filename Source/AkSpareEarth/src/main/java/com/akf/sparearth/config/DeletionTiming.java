package com.akf.sparearth.config;

/** 資源ワールドを削除するタイミング（基本設計 7章）。 */
public enum DeletionTiming {
	/** 全員いなくなってから emptyGraceSeconds 秒後。 */
	ON_EMPTY,
	/** サーバー停止時。 */
	ON_SERVER_STOP,
	/** 作成から intervalMinutes 分後（実時間）。 */
	INTERVAL,
	/** 毎日 dailyResetTime（サーバーのローカル時刻）。 */
	DAILY,
	/** /akspareearth reset のときだけ。 */
	MANUAL;

	/** 削除予定時刻（deleteAt）を持つモードか。 */
	public boolean isScheduled() {
		return this == INTERVAL || this == DAILY;
	}
}
