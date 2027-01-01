package com.resolvex.ticket.ticket;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

/** Every query here is limited to one tenant, except the two that find work for the background job. */
public interface TicketAssignmentRepository extends JpaRepository<TicketAssignment, UUID> {

	/** Who has the ticket now. Empty once it is resolved. */
	Optional<TicketAssignment> findByTrackingCodeAndTenantIdAndEndedAtIsNull(String trackingCode, UUID tenantId);

	/** Everyone who has had the ticket, first to last. */
	List<TicketAssignment> findByTrackingCodeAndTenantIdOrderByAssignedAt(String trackingCode, UUID tenantId);

	/** What an employee has now. */
	List<TicketAssignment> findByTenantIdAndEmployeeIdAndEndedAtIsNullOrderByAssignedAtDesc(UUID tenantId,
			UUID employeeId);

	/** What an employee had before, resolved by them or escalated to someone else. */
	List<TicketAssignment> findTop50ByTenantIdAndEmployeeIdAndEndedAtIsNotNullOrderByEndedAtDesc(UUID tenantId,
			UUID employeeId);

	/** Tickets of any company that are due another look for an employee. */
	List<TicketAssignment> findTop50ByNextTryAtLessThanEqualOrderByNextTryAt(Instant now);

	/** Tickets of any company that have an employee but no deadlines yet. */
	List<TicketAssignment> findTop50ByEmployeeIdIsNotNullAndEndedAtIsNullAndClaimDueAtIsNullOrderByAssignedAt();

	/** People who never had a ticket are not in the answer. */
	@Query("""
			SELECT new com.resolvex.ticket.ticket.Workload(a.employeeId,
			  SUM(CASE WHEN a.endedAt IS NULL THEN 1L ELSE 0L END), MAX(a.assignedAt))
			FROM TicketAssignment a
			WHERE a.tenantId = :tenantId AND a.employeeId IN :employeeIds
			GROUP BY a.employeeId
			""")
	List<Workload> workloads(UUID tenantId, Collection<UUID> employeeIds);

	/** Only while the ticket is still waiting, so this never undoes an assignment made in the meantime. */
	@Transactional
	@Modifying
	@Query("""
			UPDATE TicketAssignment a SET a.nextTryAt = :next
			WHERE a.trackingCode = :trackingCode AND a.tenantId = :tenantId AND a.nextTryAt IS NOT NULL
			""")
	void postpone(String trackingCode, UUID tenantId, Instant next);

}
