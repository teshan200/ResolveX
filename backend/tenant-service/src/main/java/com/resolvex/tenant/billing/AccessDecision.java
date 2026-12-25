package com.resolvex.tenant.billing;

import java.time.Duration;
import java.time.Instant;

/**
 * Whether a company may use the product. {@code endsAt} is when the trial or the grace period ends (or ended).
 * NO_PLAN is not blocked by the server: the web app sends the administrator to choose a plan.
 */
public record AccessDecision(Level level, String reason, Instant endsAt) {

	public enum Level {

		FULL, GRACE, BLOCKED, NO_PLAN

	}

	static final Duration PAYMENT_GRACE = Duration.ofDays(7);

	static AccessDecision of(Subscription subscription, Instant now) {
		if (subscription == null) {
			return new AccessDecision(Level.NO_PLAN, "NONE", null);
		}
		return switch (subscription.getStatus()) {
			case ACTIVE -> new AccessDecision(Level.FULL, "ACTIVE", null);
			case CANCELLED -> {
				// The month already paid for stays usable.
				Instant end = subscription.getPaidUntil();
				yield end != null && now.isBefore(end) ? new AccessDecision(Level.FULL, "CANCELLED", end)
						: new AccessDecision(Level.BLOCKED, "CANCELLED", end);
			}
			case TRIALING -> {
				Instant end = subscription.getTrialEndsAt();
				yield now.isBefore(end) ? new AccessDecision(Level.FULL, "TRIALING", end)
						: new AccessDecision(Level.BLOCKED, "TRIAL_EXPIRED", end);
			}
			case PAST_DUE -> {
				Instant since = subscription.getPastDueSince();
				Instant end = (since == null ? now : since).plus(PAYMENT_GRACE)
					.plus(Duration.ofDays(subscription.getGraceExtraDays()));
				yield new AccessDecision(now.isBefore(end) ? Level.GRACE : Level.BLOCKED, "PAST_DUE", end);
			}
		};
	}

}
