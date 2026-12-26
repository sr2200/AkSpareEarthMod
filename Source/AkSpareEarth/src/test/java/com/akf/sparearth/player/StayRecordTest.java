package com.akf.sparearth.player;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 使った滞在時間の計算（基本設計 8.6、詳細設計 7.8）。 */
class StayRecordTest {
	private static final long MIN = 60_000L;
	private static final long LIMIT = 90 * MIN;

	@Test
	void newPlayerHasTheFullLimit() {
		assertEquals(LIMIT, StayRecord.EMPTY.recovered(1_700_000_000_000L, 100).remaining(LIMIT));
	}

	@Test
	void usedTimeIsCarriedOver() {
		StayRecord left = new StayRecord(0, 0, 0).spent(30 * MIN);
		assertEquals(60 * MIN, left.remaining(LIMIT));
		assertEquals(60 * MIN, left.recovered(500 * MIN, 0).remaining(LIMIT), "回復 0% では戻らない");
		assertEquals(70 * MIN, left.recovered(40 * MIN, 100).remaining(LIMIT));
		assertEquals(65 * MIN, left.recovered(40 * MIN, 50).remaining(LIMIT));
		assertEquals(LIMIT, left.recovered(500 * MIN, 100).remaining(LIMIT), "制限より多くは戻らない");
	}

	@Test
	void bonusExtendsAndShortens() {
		StayRecord used = new StayRecord(80 * MIN, 0, 0);
		assertEquals(40 * MIN, used.withBonus(30 * MIN).remaining(LIMIT));
		assertEquals(0, used.withBonus(-30 * MIN).remaining(LIMIT), "負にはならない");
		assertEquals(30 * MIN, used.withBonus(30 * MIN).recovered(999 * MIN, 100).bonusMs(), "回復しても延ばした分は残る");
	}

	@Test
	void clockGoingBackDoesNotBreak() {
		StayRecord r = new StayRecord(10 * MIN, 0, 100 * MIN);
		assertEquals(10 * MIN, r.recovered(50 * MIN, 100).usedMs());
		assertEquals(10 * MIN, r.spent(50 * MIN).usedMs());
	}
}
