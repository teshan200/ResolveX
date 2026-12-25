package com.resolvex.tenant.coupon;

import java.math.BigDecimal;
import java.util.UUID;

/** What a code does to a company's first payment. Later months cost the full monthly price. */
public record CouponQuote(UUID couponId, String code, BigDecimal monthlyPrice, BigDecimal discount, BigDecimal firstPayment) {
}
