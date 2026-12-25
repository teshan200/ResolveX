package com.resolvex.tenant.coupon;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CouponRedemptionRepository extends JpaRepository<CouponRedemption, UUID> {

	long countByCouponId(UUID couponId);

	boolean existsByCouponIdAndTenantId(UUID couponId, UUID tenantId);

	List<CouponRedemption> findByCouponIdInOrderByUsedAtDesc(Collection<UUID> couponIds);

}
