package com.akf.sparearth.player;

/** 入場のきっかけ（詳細設計 6.1）。 */
public enum EntrySource {
	COMMAND,
	/** 入場用ポータル（ネザライトブロック・ダイヤブロックの枠のネザーポータル。詳細設計 12.1）。 */
	PORTAL,
	/** ほかの Mod（api パッケージ）。 */
	API
}
