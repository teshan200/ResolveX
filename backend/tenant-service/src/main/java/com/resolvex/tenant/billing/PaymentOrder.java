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

	@Column(name = "coupon_id")
	private UUID couponId;

	@Column(name = "discount_amount", nullable = false, precision = 12, scale = 2)
	private BigDecimal discount = BigDecimal.ZERO;

	@Column(name = "coupon_email")
	private String couponEmail;

	@Column(name = "tenant_kind", length = 10)
	private String tenantKind;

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

	void discount(UUID couponId, BigDecimal discount, String adminEmail, boolean paidBefore) {
		this.couponId = couponId;
		this.discount = discount;
		this.couponEmail = adminEmail;
		this.tenantKind = paidBefore ? "EXISTING" : "NEW";
	}

	UUID getCouponId() {
		return this.couponId;
	}

	BigDecimal getDiscount() {
		return this.discount;
	}

	String getCouponEmail() {
		return this.couponEmail;
	}

	boolean wasPaidBefore() {
		return "EXISTING".equals(this.tenantKind);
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
