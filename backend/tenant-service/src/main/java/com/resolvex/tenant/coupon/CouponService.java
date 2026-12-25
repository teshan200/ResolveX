package com.resolvex.tenant.coupon;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.tenant.common.ApiException;
import com.resolvex.tenant.tenant.Tenant;
import com.resolvex.tenant.tenant.TenantRepository;

@Service
class CouponService {

	/** Expiry dates are days in Sri Lanka. */
	private static final ZoneId ZONE = ZoneId.of("Asia/Colombo");

	private final CouponRepository coupons;

	private final CouponRedemptionRepository redemptions;

	private final TenantRepository tenants;

	private final Clock clock;

	CouponService(CouponRepository coupons, CouponRedemptionRepository redemptions, TenantRepository tenants,
			Clock clock) {
		this.coupons = coupons;
		this.redemptions = redemptions;
		this.tenants = tenants;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public List<CouponView> list() {
		return views(this.coupons.findByDeletedAtIsNullOrderByCreatedAtDesc());
	}

	@Transactional(readOnly = true)
	public CouponView get(UUID id) {
		return view(find(id));
	}

	@Transactional
	public CouponView create(CouponDetails details) {
		check(details, null);
		if (this.coupons.existsByCodeAndDeletedAtIsNull(details.code())) {
			throw taken();
		}
		return view(save(new Coupon(details, this.clock.instant())));
	}

	/** After the first use, what the company was promised (code, discount, audience) can no longer change. */
	@Transactional
	public CouponView update(UUID id, CouponDetails details) {
		Coupon coupon = find(id);
		check(details, coupon);
		int used = view(coupon).redemptions().size();
		if (used > 0 && (!coupon.getCode().equals(details.code())
				|| coupon.getDiscountType() != details.discountType() || coupon.getValue() != details.value()
				|| coupon.getAudience() != details.audience())) {
			throw ApiException.conflict("This coupon has been used, so its code, discount and audience are locked.",
					"code");
		}
		if (details.maxTenants() != null && details.maxTenants() < used) {
			throw ApiException.badRequest("Companies have already used this coupon more often than that",
					Map.of("maxTenants", "Cannot be lower than " + used));
		}
		if (!coupon.getCode().equals(details.code())
				&& this.coupons.existsByCodeAndDeletedAtIsNull(details.code())) {
			throw taken();
		}
		coupon.change(details, this.clock.instant());
		return view(save(coupon));
	}

	@Transactional
	public CouponView setPaused(UUID id, boolean paused) {
		Coupon coupon = find(id);
		coupon.setPaused(paused, this.clock.instant());
		return view(coupon);
	}

	@Transactional
	public void delete(UUID id) {
		find(id).delete(this.clock.instant());
	}

	private Coupon find(UUID id) {
		return this.coupons.findByIdAndDeletedAtIsNull(id)
			.orElseThrow(() -> ApiException.notFound("Coupon not found"));
	}

	private Coupon save(Coupon coupon) {
		try {
			return this.coupons.saveAndFlush(coupon);
		}
		catch (DataIntegrityViolationException ex) {
			// Someone else took the code between our check and the save.
			throw taken();
		}
	}

	private static ApiException taken() {
		return ApiException.conflict("Another coupon already uses this code.", "code");
	}

	private void check(CouponDetails details, Coupon current) {
		if (details.discountType() == DiscountType.PERCENT && details.value() > 100) {
			throw ApiException.badRequest("A percentage cannot be more than 100", Map.of("value", "1 to 100"));
		}
		LocalDate expiresOn = details.expiresOn();
		// An already expired coupon can still be edited, as long as its date is left alone.
		boolean unchanged = current != null && Objects.equals(current.getExpiresOn(), expiresOn);
		if (expiresOn != null && !unchanged && expiresOn.isBefore(LocalDate.ofInstant(this.clock.instant(), ZONE))) {
			throw ApiException.badRequest("The expiry date is in the past",
					Map.of("expiresOn", "Choose today or a later date"));
		}
	}

	private CouponView view(Coupon coupon) {
		return views(List.of(coupon)).get(0);
	}

	private List<CouponView> views(List<Coupon> found) {
		List<CouponRedemption> uses = this.redemptions
			.findByCouponIdInOrderByUsedAtDesc(found.stream().map(Coupon::getId).toList());
		Map<UUID, String> names = this.tenants.findAllById(uses.stream().map(CouponRedemption::getTenantId).toList())
			.stream()
			.collect(Collectors.toMap(Tenant::getId, Tenant::getCompanyName));
		Map<UUID, List<CouponView.Use>> byCoupon = uses.stream()
			.collect(Collectors.groupingBy(CouponRedemption::getCouponId,
					Collectors.mapping((use) -> new CouponView.Use(use.getId(), use.getTenantId(),
							names.getOrDefault(use.getTenantId(), ""), use.getAdminEmail(), use.getPlanId(),
							use.getTenantKind(), use.getDiscountAmount(), use.getInvoiceRef(), use.getUsedAt()),
							Collectors.toList())));
		return found.stream()
			.map((coupon) -> new CouponView(coupon.getId(), coupon.getCode(), coupon.getDescription(),
					coupon.getDiscountType(), coupon.getValue(), coupon.getAudience(), coupon.getExpiresOn(),
					coupon.getMaxTenants(), coupon.isPaused(), coupon.getCreatedAt(),
					byCoupon.getOrDefault(coupon.getId(), List.of())))
			.toList();
	}

}
