package com.resolvex.tenant.billing;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentOrderRepository extends JpaRepository<PaymentOrder, UUID> {

}
