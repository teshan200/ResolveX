package com.resolvex.feedback.submission;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Simple checks that catch scripts and double sends without looking at what the customer wrote (see
 * {@code resolvex.spam} in application.yml).
 *
 * @param minFillTime a form sent sooner than this after it was opened is refused; zero switches the check off
 * @param duplicateWindow the same answers sent again from the same address to the same QR code within this time are
 * treated as one submission; zero switches the check off
 */
@ConfigurationProperties(prefix = "resolvex.spam")
public record SpamProperties(Duration minFillTime, Duration duplicateWindow) {

	public SpamProperties {
		minFillTime = (minFillTime == null) ? Duration.ZERO : minFillTime;
		duplicateWindow = (duplicateWindow == null) ? Duration.ZERO : duplicateWindow;
		if (minFillTime.isNegative() || duplicateWindow.isNegative()) {
			throw new IllegalArgumentException("resolvex.spam durations cannot be negative");
		}
	}

}
