package com.resolvex.feedback.submission;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class DuplicateGuardTests {

	private static final class ManualClock extends Clock {

		private long now = 5_000_000;

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return Instant.ofEpochMilli(this.now);
		}

	}

	@Test
	void remembersWithinTheWindowThenForgets() {
		ManualClock clock = new ManualClock();
		DuplicateGuard guard = new DuplicateGuard(clock, Duration.ofMinutes(10));

		assertTrue(guard.find("a").isEmpty());
		guard.remember("a", "RX-AAAAAAAA");
		assertEquals("RX-AAAAAAAA", guard.find("a").orElseThrow());
		assertTrue(guard.find("b").isEmpty());

		clock.now += Duration.ofMinutes(10).toMillis();
		assertTrue(guard.find("a").isEmpty());
	}

	@Test
	void expiredEntriesAreCleanedUp() {
		ManualClock clock = new ManualClock();
		DuplicateGuard guard = new DuplicateGuard(clock, Duration.ofMinutes(1));
		guard.remember("a", "RX-AAAAAAAA");
		guard.remember("b", "RX-BBBBBBBB");
		assertEquals(2, guard.size());

		clock.now += Duration.ofMinutes(2).toMillis();
		guard.cleanUp();

		assertEquals(0, guard.size());
	}

	@Test
	void aZeroWindowSwitchesItOff() {
		DuplicateGuard guard = new DuplicateGuard(new ManualClock(), Duration.ZERO);

		assertFalse(guard.enabled());
		guard.remember("a", "RX-AAAAAAAA");
		assertTrue(guard.find("a").isEmpty());
		assertEquals(0, guard.size());
	}

}
