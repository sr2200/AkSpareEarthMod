package com.akf.sparearth.player;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 1 人が今の世代で使った滞在時間（基本設計 8.6、詳細設計 7.8）。世代を作る時に消す。
 *
 * @param usedMs  使った時間
 * @param bonusMs 設定の制限に足す時間（コマンド・API で延ばした分。負なら縮めた分）
 * @param asOf    usedMs を書いた時刻（エポックミリ秒）。中にいる間は入った時刻、外にいる間は出た時刻
 */
public record StayRecord(long usedMs, long bonusMs, long asOf) {
	public static final StayRecord EMPTY = new StayRecord(0, 0, 0);

	public static final Codec<StayRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.optionalFieldOf("used", 0L).forGetter(StayRecord::usedMs),
			Codec.LONG.optionalFieldOf("bonus", 0L).forGetter(StayRecord::bonusMs),
			Codec.LONG.optionalFieldOf("asOf", 0L).forGetter(StayRecord::asOf)
	).apply(i, StayRecord::new));

	/** 外にいた間の回復を入れて、now の時点に直す。recoveryPercent は外の 1 分で戻る割合（100 = 1 分）。 */
	public StayRecord recovered(long now, int recoveryPercent) {
		long outside = Math.max(0, now - asOf);
		// 先に割って、長い時間でもあふれないようにする
		long back = (long) (outside * (recoveryPercent / 100.0));
		return new StayRecord(Math.max(0, usedMs - back), bonusMs, now);
	}

	/** 中にいた時間（asOf から now まで）を足す。 */
	public StayRecord spent(long now) {
		return new StayRecord(usedMs + Math.max(0, now - asOf), bonusMs, now);
	}

	public StayRecord withBonus(long addMs) {
		return new StayRecord(usedMs, bonusMs + addMs, asOf);
	}

	/** asOf の時点での残り（負にはしない）。 */
	public long remaining(long limitMs) {
		return Math.max(0, limitMs + bonusMs - usedMs);
	}
}
