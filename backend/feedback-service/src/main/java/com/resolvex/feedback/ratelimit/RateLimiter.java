package com.resolvex.feedback.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Lets at most {@code max} requests through per key in any {@code window}, counted from the moment of each request
 * (a sliding window, so there is no burst at the edge of a fixed minute). A key is anything: a client address, a QR
 * code.
 *
 * <p>
 * The counts live in this server's memory. That is right for one instance; with several instances behind a load
 * balancer each would count on its own, and the counting would move to the gateway or a shared store. Idle keys are
 * dropped now and then, so the memory does not grow with the number of clients seen.
 */
public class RateLimiter {

	/** The answer: let the request through, or refuse it and say how long until it would be allowed. */
	public record Decision(boolean allowed, Duration retryAfter) {

		static Decision allow() {
			return new Decision(true, Duration.ZERO);
		}

		static Decision deny(Duration retryAfter) {
			return new Decision(false, retryAfter);
		}

	}

	private static final int CLEANUP_EVERY = 1000;

	private final Clock clock;

	private final long idleMillis;

	private final ConcurrentHashMap<String, Deque<Long>> hits = new ConcurrentHashMap<>();

	private final AtomicInteger calls = new AtomicInteger();

	/**
	 * @param longestWindow the longest window used with this limiter; a key unused for that long is forgotten
	 */
	public RateLimiter(Clock clock, Duration longestWindow) {
		this.clock = clock;
		this.idleMillis = longestWindow.toMillis();
	}

	/** Counts this request for the key and says whether it is within the limit. A refused request is not counted. */
	public Decision tryAcquire(String key, int max, Duration window) {
		long now = this.clock.millis();
		long windowMillis = window.toMillis();
		Decision decision;
		Deque<Long> recent = this.hits.computeIfAbsent(key, (k) -> new ArrayDeque<>());
		synchronized (recent) {
			while (!recent.isEmpty() && now - recent.peekFirst() >= windowMillis) {
				recent.pollFirst();
			}
			if (recent.size() >= max) {
				long wait = windowMillis - (now - recent.peekFirst());
				decision = Decision.deny(Duration.ofMillis(Math.max(wait, 1)));
			}
			else {
				recent.addLast(now);
				decision = Decision.allow();
			}
		}
		if (this.calls.incrementAndGet() % CLEANUP_EVERY == 0) {
			forgetIdleKeys(now);
		}
		return decision;
	}

	/** How many keys are being remembered (for tests and monitoring). */
	int size() {
		return this.hits.size();
	}

	void forgetIdleKeys(long now) {
		this.hits.entrySet().removeIf((entry) -> {
			Deque<Long> recent = entry.getValue();
			synchronized (recent) {
				return recent.isEmpty() || now - recent.peekLast() >= this.idleMillis;
			}
		});
	}

}
