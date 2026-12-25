package com.akf.sparearth.player;

/** 資源ワールドから出る理由（詳細設計 6.1）。 */
public enum LeaveReason {
	COMMAND,
	LOGOUT,
	SERVER_STOP,
	WORLD_RESET,
	TIME_LIMIT,
	PORTAL,
	/** ほかの Mod（api パッケージ）。 */
	API;

	/** その場ではなく、次のログイン時に通知するか。 */
	public boolean notifyOnNextLogin() {
		return this == LOGOUT || this == SERVER_STOP;
	}
}
