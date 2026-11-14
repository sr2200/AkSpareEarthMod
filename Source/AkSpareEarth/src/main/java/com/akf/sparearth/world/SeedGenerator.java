package com.akf.sparearth.world;

import java.security.SecureRandom;

/** シード値の決定（基本設計 6章）。現世のシード値は使わない・混ぜない。 */
public final class SeedGenerator {
	private static final SecureRandom RANDOM = new SecureRandom();

	private SeedGenerator() {
	}

	/** 前の世代と違う 64 ビットの乱数を返す。 */
	public static long next(long previous) {
		long seed;
		do {
			seed = RANDOM.nextLong();
		} while (seed == previous);
		return seed;
	}
}
