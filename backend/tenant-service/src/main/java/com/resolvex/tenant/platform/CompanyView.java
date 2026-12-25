package com.resolvex.tenant.platform;

import java.time.Instant;
import java.util.UUID;

import com.resolvex.tenant.billing.SubscriptionSummary;

/**
 * One customer company. {@code admin} is its first administrator and {@code subscription} is null until
 * a plan is chosen. Only facts this service stores are here.
 */
public record CompanyView(UUID id, String name, CompanyStatus status, Instant createdAt, Instant lastActivityAt,
		int users, Admin admin,
		SubscriptionSummary subscription) {

	public record Admin(String name, String email, Instant lastSeenAt) {
	}

}
