package com.resolvex.tenant.coupon;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CouponRepository extends JpaRepository<Coupon, UUID> {

	List<Coupon> findByDeletedAtIsNullOrderByCreatedAtDesc();

	Optional<Coupon> findByIdAndDeletedAtIsNull(UUID id);

	Optional<Coupon> findByCodeAndDeletedAtIsNull(String code);

	boolean existsByCodeAndDeletedAtIsNull(String code);

}
