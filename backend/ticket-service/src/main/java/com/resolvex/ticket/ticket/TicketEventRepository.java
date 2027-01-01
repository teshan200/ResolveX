package com.resolvex.ticket.ticket;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Every query here is limited to one tenant. */
public interface TicketEventRepository extends JpaRepository<TicketEvent, Long> {

	List<TicketEvent> findByTrackingCodeAndTenantIdOrderByIdDesc(String trackingCode, UUID tenantId);

}
