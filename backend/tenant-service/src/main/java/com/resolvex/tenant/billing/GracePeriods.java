package com.resolvex.tenant.billing;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.tenant.common.ApiException;

/** Gives a company with a failed payment more time before it is blocked. */
@Component
public class GracePeriods {

	/** The most that can be added for one payment failure, over all extensions. */
	public static final int MAX_EXTRA_DAYS = 30;

	private final SubscriptionRepository subscriptions;

	private final Clock clock;

	GracePeriods(SubscriptionRepository subscriptions, Clock clock) {
		this.subscriptions = subscriptions;
		this.clock = clock;
	}

	/** Returns the extra days now added in total. */
	@Transactional(propagation = Propagation.MANDATORY)
	public int extend(UUID tenantId, int days) {
		Instant now = this.clock.instant();
		Subscription subscription = this.subscriptions.findByTenantId(tenantId)
			.filter((found) -> found.getStatus() == SubscriptionStatus.PAST_DUE)
			.orElseThrow(() -> ApiException.conflict("This company has no failed payment.", "status"));
		int left = MAX_EXTRA_DAYS - subscription.getGraceExtraDays();
		if (days > left) {
			String message = left == 0 ? "The grace period cannot be extended any further."
					: "Only " + left + " more days can be added.";
			throw ApiException.badRequest(message, Map.of("days", message));
		}
		subscription.extendGrace(days, now);
		if (!now.isBefore(AccessDecision.of(subscription, now).endsAt())) {
			// Throwing rolls the change back.
			String message = "The grace period ended too long ago for this many days to reopen access.";
			throw ApiException.badRequest(message, Map.of("days", message));
		}
		return subscription.getGraceExtraDays();
	}

}
