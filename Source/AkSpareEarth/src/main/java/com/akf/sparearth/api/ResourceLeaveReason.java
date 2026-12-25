package com.akf.sparearth.api;

/** 資源ワールドから出た理由。あとの版で増えることがある。 */
public enum ResourceLeaveReason {
	/** /akspareearth leave。 */
	COMMAND,
	/** 帰還用ポータル。 */
	PORTAL,
	LOGOUT,
	SERVER_STOP,
	/** 世代が消えるため。 */
	WORLD_RESET,
	/** 滞在時間が切れたため。 */
	TIME_LIMIT,
	/** 死んで外にリスポーンした。 */
	RESPAWN,
	/** API・/tp など。 */
	OTHER
}
