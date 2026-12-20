package com.resolvex.tenant.billing;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

	boolean existsByPayherePaymentIdAndStatusCode(String payherePaymentId, int statusCode);

}
