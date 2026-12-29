package com.resolvex.tenant.billing;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A company's plan: on our free trial, or paid through PayHere. */
@Entity
@Table(name = "subscriptions")
public class Subscription {

	@Id
	private UUID id;

	@Column(name = "tenant_id", nullable = false, unique = true)
	private UUID tenantId;

	@Enumerated(EnumType.STRING)
	@Column(name = "plan_id", nullable = false, length = 20)
	private Plan plan;

	@Column(nullable = false)
	private int outlets;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal amount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private SubscriptionStatus status;

	@Column(name = "trial_ends_at")
	private Instant trialEndsAt;

	@Column(name = "payhere_subscription_id", length = 64)
	private String payhereSubscriptionId;

	@Column(name = "next_payment_on")
	private LocalDate nextPaymentOn;

	@Column(name = "past_due_since")
	private Instant pastDueSince;

	/** Days a super admin added to the grace period of the current payment failure. */
	@Column(name = "grace_extra_days", nullable = false)
	private int graceExtraDays;

	@Column(name = "trial_reminder_sent_at")
	private Instant trialReminderSentAt;

	@Column(name = "paid_until")
	private Instant paidUntil;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Subscription() {
	}

	private Subscription(UUID tenantId, Plan plan, int outlets, BigDecimal amount, SubscriptionStatus status,
			Instant trialEndsAt, Instant now) {
		this.id = UUID.randomUUID();
		this.tenantId = tenantId;
		this.plan = plan;
		this.outlets = outlets;
		this.amount = amount;
		this.status = status;
		this.trialEndsAt = trialEndsAt;
		this.createdAt = now;
		this.updatedAt = now;
	}

	static Subscription trial(UUID tenantId, Plan plan, int outlets, Instant trialEndsAt, Instant now) {
		return new Subscription(tenantId, plan, outlets, plan.monthlyPrice(outlets), SubscriptionStatus.TRIALING,
				trialEndsAt, now);
	}

	static Subscription paid(UUID tenantId, Plan plan, int outlets, BigDecimal amount, Instant now) {
		return new Subscription(tenantId, plan, outlets, amount, SubscriptionStatus.ACTIVE, null, now);
	}

	void activate(Plan plan, int outlets, BigDecimal amount, String payhereSubscriptionId, LocalDate nextPaymentOn,
			Instant now) {
		this.plan = plan;
		this.outlets = outlets;
		this.amount = amount;
		this.status = SubscriptionStatus.ACTIVE;
		this.payhereSubscriptionId = payhereSubscriptionId;
		this.nextPaymentOn = nextPaymentOn;
		this.pastDueSince = null;
		this.graceExtraDays = 0;
		this.paidUntil = now.atZone(ZoneOffset.UTC).plusMonths(1).toInstant();
		this.updatedAt = now;
	}

	void changeStatus(SubscriptionStatus status, Instant now) {
		// Retries report the same failure again; the grace period counts from the first one.
		if (status == SubscriptionStatus.PAST_DUE && this.pastDueSince == null) {
			this.pastDueSince = now;
		}
		this.status = status;
		this.updatedAt = now;
	}

	/** Ends access now, including the rest of a month: the payment did not cover it. */
	void revoke(Instant now) {
		this.status = SubscriptionStatus.CANCELLED;
		this.paidUntil = now;
		this.updatedAt = now;
	}

	void extendGrace(int days, Instant now) {
		this.graceExtraDays += days;
		this.updatedAt = now;
	}

	int getGraceExtraDays() {
		return this.graceExtraDays;
	}

	Plan getPlan() {
		return this.plan;
	}

	int getOutlets() {
		return this.outlets;
	}

	BigDecimal getAmount() {
		return this.amount;
	}

	SubscriptionStatus getStatus() {
		return this.status;
	}

	Instant getTrialEndsAt() {
		return this.trialEndsAt;
	}

	String getPayhereSubscriptionId() {
		return this.payhereSubscriptionId;
	}

	UUID getTenantId() {
		return this.tenantId;
	}

	Instant getPastDueSince() {
		return this.pastDueSince;
	}

	void markTrialReminderSent(Instant now) {
		this.trialReminderSentAt = now;
	}

	Instant getPaidUntil() {
		return this.paidUntil;
	}

	LocalDate getNextPaymentOn() {
		return this.nextPaymentOn;
	}

}
