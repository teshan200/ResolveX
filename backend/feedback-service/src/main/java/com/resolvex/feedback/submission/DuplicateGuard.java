package com.resolvex.feedback.submission;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Remembers for a while what each address has just submitted, so the same answers sent again (a second tap that got a
 * new Idempotency-Key, a script replaying a request) are answered with the first tracking code instead of being saved
 * twice.
 *
 * <p>
 * Two different people with the same answers do not collide, because the address is part of what is compared. The
 * memory is this server's own: with several instances each would remember separately, which only makes the check
 * weaker, never wrong. Entries expire, and expired ones are dropped now and then.
 */
class DuplicateGuard {

	private record Seen(String trackingCode, long expiresAt) {
	}

	private static final int CLEANUP_EVERY = 500;

	private final Clock clock;

	private final long windowMillis;

	private final ConcurrentHashMap<String, Seen> seen = new ConcurrentHashMap<>();

	private final AtomicInteger calls = new AtomicInteger();

	DuplicateGuard(Clock clock, Duration window) {
		this.clock = clock;
		this.windowMillis = window.toMillis();
	}

	boolean enabled() {
		return this.windowMillis > 0;
	}

	/** The tracking code of the same submission made earlier within the window, if there is one. */
	Optional<String> find(String fingerprint) {
		if (!enabled()) {
			return Optional.empty();
		}
		Seen earlier = this.seen.get(fingerprint);
		if (earlier == null || earlier.expiresAt() <= this.clock.millis()) {
			return Optional.empty();
		}
		return Optional.of(earlier.trackingCode());
	}

	void remember(String fingerprint, String trackingCode) {
		if (!enabled()) {
			return;
		}
		long now = this.clock.millis();
		this.seen.put(fingerprint, new Seen(trackingCode, now + this.windowMillis));
		if (this.calls.incrementAndGet() % CLEANUP_EVERY == 0) {
			this.seen.values().removeIf((entry) -> entry.expiresAt() <= now);
		}
	}

	int size() {
		return this.seen.size();
	}

	void cleanUp() {
		long now = this.clock.millis();
		this.seen.values().removeIf((entry) -> entry.expiresAt() <= now);
	}

}
