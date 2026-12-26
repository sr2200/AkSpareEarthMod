package com.akf.sparearth.api;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * 資源ワールドの今の状態（呼んだ時点の写し）。
 *
 * @param dimension  ディメンション ID。世代が変わっても同じなので、世代の区別には generation を使う
 * @param generation 世代番号（1 から。まだ作ったことがなければ 0）。state が NONE なら最後に消えた世代
 * @param name       世代の名前。世代が無ければ「資源ワールド」など
 * @param createdAt  作った日時（エポックミリ秒）
 * @param expiresAt  消える予定の日時（エポックミリ秒）。決まっていなければ 0
 * @param theme      世代のテーマ：{@code normal}（平常）・{@code rugged}（険しい山）・{@code vast}（広い大地）・{@code ruins}（遺跡）・
 *                   {@code veins}（鉱脈）・{@code gems}（宝石）。
 *                   資源ワールドだけに付く。種類は増えることがあるので、知らない値は平常と同じに扱うこと
 */
public record ResourceWorldInfo(ResourceWorldKind kind, ResourceKey<Level> dimension, boolean enabled, State state,
								long generation, Component name, long createdAt, long expiresAt, String theme) {
	public enum State {
		/** 世代が無い（次に誰かが入る時に作る）。 */
		NONE,
		/** 入れる。 */
		OPEN,
		/** もうすぐ消えるので入れない。 */
		CLOSING,
		/** 削除中。 */
		DELETING
	}

	/** 今ある世代か（OPEN・CLOSING）。 */
	public boolean exists() {
		return state == State.OPEN || state == State.CLOSING;
	}
}
