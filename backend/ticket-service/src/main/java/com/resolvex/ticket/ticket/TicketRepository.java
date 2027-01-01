package com.resolvex.ticket.ticket;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Every query here is limited to one tenant. */
public interface TicketRepository extends JpaRepository<Ticket, String> {

	Optional<Ticket> findByTrackingCodeAndTenantId(String trackingCode, UUID tenantId);

	List<Ticket> findByTenantIdAndTrackingCodeIn(UUID tenantId, Collection<String> trackingCodes);

}
