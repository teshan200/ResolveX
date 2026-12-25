package com.resolvex.tenant.coupon;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** A coupon with everyone who used it, newest first. */
record CouponView(UUID id, String code, String description, DiscountType discountType, int value,
		CouponAudience audience, LocalDate expiresOn, Integer maxTenants, boolean paused, Instant createdAt,
		List<Use> redemptions) {

	record Use(UUID id, UUID companyId, String companyName, String adminEmail, String planId, String tenantKind,
			BigDecimal discountAmount, String invoiceRef, Instant usedAt) {
	}

}
