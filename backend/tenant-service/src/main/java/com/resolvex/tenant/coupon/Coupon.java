package com.resolvex.tenant.coupon;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A discount code, taken off a company's first payment. */
@Entity
@Table(name = "coupons")
public class Coupon {

	@Id
	private UUID id;

	@Column(nullable = false, length = 30)
	private String code;

	@Column(nullable = false, length = 200)
	private String description;

	@Enumerated(EnumType.STRING)
	@Column(name = "discount_type", nullable = false, length = 10)
	private DiscountType discountType;

	@Column(name = "discount_value", nullable = false)
	private int value;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private CouponAudience audience;

	@Column(name = "expires_on")
	private LocalDate expiresOn;

	@Column(name = "max_tenants")
	private Integer maxTenants;

	@Column(nullable = false)
	private boolean paused;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "deleted_at")
	private Instant deletedAt;

	protected Coupon() {
	}

	Coupon(CouponDetails details, Instant now) {
		this.id = UUID.randomUUID();
		this.createdAt = now;
		change(details, now);
	}

	void change(CouponDetails details, Instant now) {
		this.code = details.code();
		this.description = details.description();
		this.discountType = details.discountType();
		this.value = details.value();
		this.audience = details.audience();
		this.expiresOn = details.expiresOn();
		this.maxTenants = details.maxTenants();
		this.updatedAt = now;
	}

	void setPaused(boolean paused, Instant now) {
		this.paused = paused;
		this.updatedAt = now;
	}

	void delete(Instant now) {
		this.deletedAt = now;
		this.updatedAt = now;
	}

	UUID getId() {
		return this.id;
	}

	String getCode() {
		return this.code;
	}

	String getDescription() {
		return this.description;
	}

	DiscountType getDiscountType() {
		return this.discountType;
	}

	int getValue() {
		return this.value;
	}

	CouponAudience getAudience() {
		return this.audience;
	}

	LocalDate getExpiresOn() {
		return this.expiresOn;
	}

	Integer getMaxTenants() {
		return this.maxTenants;
	}

	boolean isPaused() {
		return this.paused;
	}

	Instant getCreatedAt() {
		return this.createdAt;
	}

}
