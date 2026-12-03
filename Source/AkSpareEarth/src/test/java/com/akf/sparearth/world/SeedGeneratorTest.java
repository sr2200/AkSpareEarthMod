package com.akf.sparearth.world;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SeedGeneratorTest {
	@Test
	void differsFromPrevious() {
		long previous = 0;
		for (int i = 0; i < 1000; i++) {
			long next = SeedGenerator.next(previous);
			assertNotEquals(previous, next);
			previous = next;
		}
	}

	@Test
	void isRandom() {
		Set<Long> seeds = new HashSet<>();
		for (int i = 0; i < 100; i++) {
			seeds.add(SeedGenerator.next(0));
		}
		assertTrue(seeds.size() > 95, "64 ビットの乱数がほとんど重ならない");
	}
}
