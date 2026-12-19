package com.resolvex.feedback.ratelimit;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The limits for the pages customers use without signing in (see {@code resolvex.rate-limit} in application.yml).
 *
 * <p>
 * Customers have no account, so the only things to count by are the address a request comes from and the QR code it
 * is for. One address can be many customers (a venue's guest Wi-Fi, or a mobile network that shares addresses), so
 * the per-address limits are generous and the per-QR-code limit is the real cap.
 *
 * @param enabled turns the limits on; they are on unless a developer or test switches them off
 * @param submitPerIp submissions from one address
 * @param submitPerQr submissions for one QR code, from anyone
 * @param openPerIp opening forms (reading them) from one address
 */
@ConfigurationProperties(prefix = "resolvex.rate-limit")
public record RateLimitProperties(boolean enabled, Limit submitPerIp, Limit submitPerQr, Limit openPerIp) {

	/** At most {@code max} requests in any {@code window}. */
	public record Limit(int max, Duration window) {

		public Limit {
			if (max < 1) {
				throw new IllegalArgumentException("A rate limit needs max of at least 1");
			}
			if (window == null || window.isZero() || window.isNegative()) {
				throw new IllegalArgumentException("A rate limit needs a window longer than zero");
			}
		}

	}

	public RateLimitProperties {
		if (enabled && (submitPerIp == null || submitPerQr == null || openPerIp == null)) {
			throw new IllegalStateException(
					"resolvex.rate-limit needs submit-per-ip, submit-per-qr and open-per-ip when it is enabled");
		}
	}

	Duration longestWindow() {
		Duration longest = Duration.ofMinutes(1);
		for (Limit limit : new Limit[] { this.submitPerIp, this.submitPerQr, this.openPerIp }) {
			if (limit != null && limit.window().compareTo(longest) > 0) {
				longest = limit.window();
			}
		}
		return longest;
	}

}
