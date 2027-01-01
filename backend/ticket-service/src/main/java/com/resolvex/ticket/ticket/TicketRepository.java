package com.resolvex.ticket.ticket;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Every query here is limited to one tenant. */
public interface TicketRepository extends JpaRepository<Ticket, String> {

	Optional<Ticket> findByTrackingCodeAndTenantId(String trackingCode, UUID tenantId);

	/** The same, and nobody else can change the ticket until the transaction ends. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT t FROM Ticket t WHERE t.trackingCode = :trackingCode AND t.tenantId = :tenantId")
	Optional<Ticket> lock(String trackingCode, UUID tenantId);

	List<Ticket> findByTenantIdAndTrackingCodeIn(UUID tenantId, Collection<String> trackingCodes);

}
