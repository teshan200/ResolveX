package com.resolvex.tenant.billing;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import com.resolvex.tenant.tenant.TenantRepository;
import com.resolvex.tenant.tenant.TenantStatus;
import com.resolvex.tenant.user.TenantUserRepository;
import com.resolvex.tenant.user.UserRole;
import com.resolvex.tenant.user.UserStatus;
import com.resolvex.tenant.verification.VerificationProperties;

/** Once, three days before a trial ends, emails the company's administrators. */
@Configuration
@EnableScheduling
class TrialReminderJob {

	private static final Logger log = LoggerFactory.getLogger(TrialReminderJob.class);

	private static final Duration NOTICE = Duration.ofDays(3);

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
		.withZone(ZoneId.of("Asia/Colombo"));

	private final SubscriptionRepository subscriptions;

	private final TenantUserRepository users;

	private final TrialReminderSender sender;

	private final VerificationProperties web;

	private final Clock clock;

	private final TenantRepository tenants;

	TrialReminderJob(SubscriptionRepository subscriptions, TenantUserRepository users, TrialReminderSender sender,
			VerificationProperties web, Clock clock, TenantRepository tenants) {
		this.subscriptions = subscriptions;
		this.users = users;
		this.sender = sender;
		this.web = web;
		this.clock = clock;
		this.tenants = tenants;
	}

	@Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT1H")
	void sendReminders() {
		Instant now = this.clock.instant();
		String link = this.web.frontendBaseUrl().replaceAll("/+$", "") + "/choose-plan";
		for (Subscription trial : this.subscriptions.findByStatusAndTrialReminderSentAtIsNullAndTrialEndsAtBetween(
				SubscriptionStatus.TRIALING, now, now.plus(NOTICE))) {
			// A suspended or deleted company is not invited to pay.
			if (this.tenants.findById(trial.getTenantId())
				.filter((tenant) -> tenant.getStatus() == TenantStatus.ACTIVE)
				.isEmpty()) {
				continue;
			}
			try {
				this.users
					.findByTenantIdAndRoleAndStatus(trial.getTenantId(), UserRole.TENANT_ADMIN, UserStatus.ACTIVE)
					.forEach((admin) -> this.sender.send(admin.getEmail(), admin.getFullName(),
							DATE.format(trial.getTrialEndsAt()), link));
				trial.markTrialReminderSent(now);
				this.subscriptions.save(trial);
			}
			catch (RuntimeException ex) {
				// Tried again in an hour.
				log.error("Could not send the trial reminder for company {}", trial.getTenantId(), ex);
			}
		}
	}

}
