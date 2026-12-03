package com.akf.sparearth.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DeletionTimingTest {
	@Test
	void onlyIntervalAndDailyAreScheduled() {
		assertTrue(DeletionTiming.INTERVAL.isScheduled());
		assertTrue(DeletionTiming.DAILY.isScheduled());
		assertFalse(DeletionTiming.ON_EMPTY.isScheduled());
		assertFalse(DeletionTiming.ON_SERVER_STOP.isScheduled());
		assertFalse(DeletionTiming.MANUAL.isScheduled());
	}
}
