package com.resolvex.tenant.billing;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {

	Optional<Subscription> findByTenantId(UUID tenantId);

	List<Subscription> findByTenantIdIn(java.util.Collection<UUID> tenantIds);

	List<Subscription> findByStatusAndTrialReminderSentAtIsNullAndTrialEndsAtBetween(SubscriptionStatus status,
			Instant from, Instant to);

}
