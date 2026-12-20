package com.resolvex.tenant.billing;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** What we asked PayHere to charge. */
@Entity
@Table(name = "payment_orders")
public class PaymentOrder {

	@Id
	private UUID id;

	@Column(name = "tenant_id", nullable = false)
	private UUID tenantId;

	@Enumerated(EnumType.STRING)
	@Column(name = "plan_id", nullable = false, length = 20)
	private Plan plan;

	@Column(nullable = false)
	private int outlets;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal amount;

	@Column(nullable = false, length = 3)
	private String currency;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected PaymentOrder() {
	}

	PaymentOrder(UUID tenantId, Plan plan, int outlets, String currency, Instant now) {
		this.id = UUID.randomUUID();
		this.tenantId = tenantId;
		this.plan = plan;
		this.outlets = outlets;
		this.amount = plan.monthlyPrice(outlets);
		this.currency = currency;
		this.createdAt = now;
	}

	UUID getId() {
		return this.id;
	}

	UUID getTenantId() {
		return this.tenantId;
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

	String getCurrency() {
		return this.currency;
	}

}
