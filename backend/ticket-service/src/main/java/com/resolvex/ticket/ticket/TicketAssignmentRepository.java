package com.resolvex.ticket.ticket;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Every query here is limited to one tenant. */
public interface TicketAssignmentRepository extends JpaRepository<TicketAssignment, UUID> {

	/** Who has the ticket now. Empty once it is resolved. */
	Optional<TicketAssignment> findByTrackingCodeAndTenantIdAndEndedAtIsNull(String trackingCode, UUID tenantId);

	/** Everyone who has had the ticket, first to last. */
	List<TicketAssignment> findByTrackingCodeAndTenantIdOrderByAssignedAt(String trackingCode, UUID tenantId);

}
