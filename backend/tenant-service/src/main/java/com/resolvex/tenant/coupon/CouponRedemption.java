package com.resolvex.tenant.coupon;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One company's use of a coupon. */
@Entity
@Table(name = "coupon_redemptions")
public class CouponRedemption {

	@Id
	private UUID id;

	@Column(name = "coupon_id", nullable = false)
	private UUID couponId;

	@Column(name = "tenant_id", nullable = false)
	private UUID tenantId;

	@Column(name = "admin_email", nullable = false)
	private String adminEmail;

	@Column(name = "plan_id", nullable = false, length = 20)
	private String planId;

	@Column(name = "tenant_kind", nullable = false, length = 10)
	private String tenantKind;

	@Column(name = "discount_amount", nullable = false, precision = 12, scale = 2)
	private BigDecimal discountAmount;

	@Column(name = "invoice_ref", nullable = false, length = 100)
	private String invoiceRef;

	@Column(name = "used_at", nullable = false)
	private Instant usedAt;

	protected CouponRedemption() {
	}

	CouponRedemption(UUID couponId, UUID tenantId, String adminEmail, String planId, String tenantKind,
			BigDecimal discountAmount, String invoiceRef, Instant usedAt) {
		this.id = UUID.randomUUID();
		this.couponId = couponId;
		this.tenantId = tenantId;
		this.adminEmail = adminEmail;
		this.planId = planId;
		this.tenantKind = tenantKind;
		this.discountAmount = discountAmount;
		this.invoiceRef = invoiceRef;
		this.usedAt = usedAt;
	}

	UUID getId() {
		return this.id;
	}

	UUID getCouponId() {
		return this.couponId;
	}

	UUID getTenantId() {
		return this.tenantId;
	}

	String getAdminEmail() {
		return this.adminEmail;
	}

	String getPlanId() {
		return this.planId;
	}

	String getTenantKind() {
		return this.tenantKind;
	}

	BigDecimal getDiscountAmount() {
		return this.discountAmount;
	}

	String getInvoiceRef() {
		return this.invoiceRef;
	}

	Instant getUsedAt() {
		return this.usedAt;
	}

}
