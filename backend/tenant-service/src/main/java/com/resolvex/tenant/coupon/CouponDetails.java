package com.resolvex.tenant.coupon;

import java.time.LocalDate;

/** What a super admin fills in, already tidied up. */
record CouponDetails(String code, String description, DiscountType discountType, int value, CouponAudience audience,
		LocalDate expiresOn, Integer maxTenants) {
}
