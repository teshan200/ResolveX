package com.resolvex.tenant.billing;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

	boolean existsByPayherePaymentIdAndStatusCode(String payherePaymentId, int statusCode);

	boolean existsByOrderIdAndStatusCode(UUID orderId, int statusCode);

	@Query("select p from Payment p, PaymentOrder o where p.orderId = o.id and o.tenantId = :tenantId "
			+ "order by p.receivedAt desc")
	List<Payment> findForTenant(UUID tenantId);

}
