package com.resolvex.tenant.coupon;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.tenant.common.ApiException;

/** Decides whether a company may use a code, and what it takes off. */
@Service
public class CouponCheck {

	/** A card payment cannot be nothing, so a discount never takes the first payment below this (LKR). */
	static final BigDecimal SMALLEST_PAYMENT = new BigDecimal("100.00");

	private final CouponRepository coupons;

	private final CouponRedemptionRepository redemptions;

	private final Clock clock;

	CouponCheck(CouponRepository coupons, CouponRedemptionRepository redemptions, Clock clock) {
		this.coupons = coupons;
		this.redemptions = redemptions;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public CouponQuote quote(String code, UUID tenantId, BigDecimal monthlyPrice, boolean paidBefore) {
		Coupon coupon = this.coupons.findByCodeAndDeletedAtIsNull(code.strip().toUpperCase(Locale.ROOT))
			.filter((found) -> !found.isPaused())
			.orElseThrow(() -> refused("This code is not valid."));
		LocalDate today = LocalDate.ofInstant(this.clock.instant(), CouponService.ZONE);
		if (coupon.getExpiresOn() != null && today.isAfter(coupon.getExpiresOn())) {
			throw refused("This code has expired.");
		}
		if (this.redemptions.existsByCouponIdAndTenantId(coupon.getId(), tenantId)) {
			throw refused("Your company has already used this code.");
		}
		if (coupon.getMaxTenants() != null
				&& this.redemptions.countByCouponId(coupon.getId()) >= coupon.getMaxTenants()) {
			throw refused("This code has reached its limit.");
		}
		if (coupon.getAudience() == CouponAudience.NEW && paidBefore) {
			throw refused("This code is only for new customers.");
		}
		if (coupon.getAudience() == CouponAudience.EXISTING && !paidBefore) {
			throw refused("This code is only for returning customers.");
		}
		BigDecimal discount = (coupon.getDiscountType() == DiscountType.PERCENT)
				? monthlyPrice.multiply(BigDecimal.valueOf(coupon.getValue()))
					.divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
				: BigDecimal.valueOf(coupon.getValue()).setScale(2);
		discount = discount.min(monthlyPrice.subtract(SMALLEST_PAYMENT));
		return new CouponQuote(coupon.getId(), coupon.getCode(), monthlyPrice, discount, monthlyPrice.subtract(discount));
	}

	/**
	 * Notes that a company paid with this coupon. The money has already been taken at the discounted price, so this
	 * is recorded even if the coupon has changed since the checkout started.
	 */
	@Transactional
	public void redeem(UUID couponId, UUID tenantId, String adminEmail, String planId, boolean paidBefore,
			BigDecimal discount, String invoiceRef) {
		if (!this.redemptions.existsByCouponIdAndTenantId(couponId, tenantId)) {
			this.redemptions.save(new CouponRedemption(couponId, tenantId, adminEmail, planId,
					paidBefore ? "EXISTING" : "NEW", discount, invoiceRef, this.clock.instant()));
		}
	}

	private static ApiException refused(String reason) {
		return ApiException.badRequest(reason, Map.of("code", reason));
	}

}
