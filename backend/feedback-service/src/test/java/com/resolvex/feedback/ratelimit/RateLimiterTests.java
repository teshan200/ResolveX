package com.resolvex.feedback.ratelimit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.resolvex.feedback.ratelimit.RateLimiter.Decision;

class RateLimiterTests {

	/** A clock the test moves by hand. */
	private static final class ManualClock extends Clock {

		private long now = 1_000_000;

		void advance(Duration by) {
			this.now += by.toMillis();
		}

		@Override
		public ZoneOffset getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(java.time.ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return Instant.ofEpochMilli(this.now);
		}

	}

	private static final Duration MINUTE = Duration.ofMinutes(1);

	private ManualClock clock;

	private RateLimiter limiter;

	@BeforeEach
	void setUp() {
		this.clock = new ManualClock();
		this.limiter = new RateLimiter(this.clock, Duration.ofMinutes(10));
	}

	@Test
	void allowsUpToTheLimitThenRefuses() {
		for (int i = 0; i < 3; i++) {
			assertTrue(this.limiter.tryAcquire("a", 3, MINUTE).allowed());
		}
		assertFalse(this.limiter.tryAcquire("a", 3, MINUTE).allowed());
		assertFalse(this.limiter.tryAcquire("a", 3, MINUTE).allowed());
	}

	@Test
	void keysAreCountedSeparately() {
		assertTrue(this.limiter.tryAcquire("a", 1, MINUTE).allowed());
		assertFalse(this.limiter.tryAcquire("a", 1, MINUTE).allowed());
		assertTrue(this.limiter.tryAcquire("b", 1, MINUTE).allowed());
	}

	@Test
	void theWindowSlidesSoOldRequestsStopCounting() {
		assertTrue(this.limiter.tryAcquire("a", 2, MINUTE).allowed());
		this.clock.advance(Duration.ofSeconds(40));
		assertTrue(this.limiter.tryAcquire("a", 2, MINUTE).allowed());
		assertFalse(this.limiter.tryAcquire("a", 2, MINUTE).allowed());

		// The first request is now 61 seconds old, the second only 21.
		this.clock.advance(Duration.ofSeconds(21));
		assertTrue(this.limiter.tryAcquire("a", 2, MINUTE).allowed());
		assertFalse(this.limiter.tryAcquire("a", 2, MINUTE).allowed());
	}

	@Test
	void aRefusalSaysHowLongToWait() {
		this.limiter.tryAcquire("a", 1, MINUTE);
		this.clock.advance(Duration.ofSeconds(15));

		Decision refused = this.limiter.tryAcquire("a", 1, MINUTE);

		assertFalse(refused.allowed());
		assertEquals(Duration.ofSeconds(45), refused.retryAfter());
	}

	@Test
	void refusedRequestsAreNotCounted() {
		this.limiter.tryAcquire("a", 1, MINUTE);
		for (int i = 0; i < 50; i++) {
			this.limiter.tryAcquire("a", 1, MINUTE);
		}
		// Hammering while refused must not push the next allowed time further away.
		this.clock.advance(MINUTE);
		assertTrue(this.limiter.tryAcquire("a", 1, MINUTE).allowed());
	}

	@Test
	void idleKeysAreForgotten() {
		this.limiter.tryAcquire("a", 5, MINUTE);
		this.limiter.tryAcquire("b", 5, MINUTE);
		assertEquals(2, this.limiter.size());

		this.clock.advance(Duration.ofMinutes(11));
		this.limiter.tryAcquire("c", 5, MINUTE);
		this.limiter.forgetIdleKeys(this.clock.millis());

		assertEquals(1, this.limiter.size());
	}

}
