package com.akf.sparearth.player;

/** 入場の結果（詳細設計 6.1）。OK は「受け付けた」という意味（出現位置の決定が非同期のため）。 */
public enum EntryResult {
	OK,
	ALREADY_INSIDE,
	PREPARING,
	DELETING,
	DISABLED,
	COOLDOWN,
	/** この世代の滞在時間を使い切った（stayCarryOver）。 */
	STAY_USED_UP,
	NO_PERMISSION,
	FAILED
}
