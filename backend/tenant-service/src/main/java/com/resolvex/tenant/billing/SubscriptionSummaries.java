package com.resolvex.tenant.billing;

import java.time.Clock;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

/** Reads the subscriptions of many companies at once, keyed by company. */
@Component
public class SubscriptionSummaries {

	private final SubscriptionRepository subscriptions;

	private final Clock clock;

	SubscriptionSummaries(SubscriptionRepository subscriptions, Clock clock) {
		this.subscriptions = subscriptions;
		this.clock = clock;
	}

	/** Companies that have not chosen a plan are absent from the result. */
	public Map<UUID, SubscriptionSummary> forCompanies(Collection<UUID> tenantIds) {
		Map<UUID, Subscription> found = this.subscriptions.findByTenantIdIn(tenantIds)
			.stream()
			.collect(Collectors.toMap(Subscription::getTenantId, Function.identity()));
		return found.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, (entry) -> summary(entry.getValue())));
	}

	private SubscriptionSummary summary(Subscription subscription) {
		boolean pastDue = subscription.getStatus() == SubscriptionStatus.PAST_DUE;
		return new SubscriptionSummary(subscription.getPlan().name(), subscription.getPlan().label(),
				subscription.getOutlets(), subscription.getAmount(), subscription.getStatus().name(),
				subscription.getTrialEndsAt(), pastDue ? subscription.getPastDueSince() : null,
				pastDue ? AccessDecision.of(subscription, this.clock.instant()).endsAt() : null,
				subscription.getGraceExtraDays(),
				subscription.getPayhereSubscriptionId() != null
						&& subscription.getStatus() != SubscriptionStatus.CANCELLED);
	}

}
