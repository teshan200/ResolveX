package com.resolvex.org.mybreak;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Every query here is limited to one tenant. */
public interface BreakRequestRepository extends JpaRepository<BreakRequest, UUID> {

	Optional<BreakRequest> findFirstByTenantIdAndEmployeeIdOrderByRequestedAtDesc(UUID tenantId, UUID employeeId);

	/** Which of these people are on a break. A request the Branch Manager has not approved yet does not count. */
	@Query("select b.employeeId from BreakRequest b where b.tenantId = :tenantId and b.employeeId in :employeeIds and b.status = com.resolvex.org.mybreak.BreakStatus.APPROVED")
	Set<UUID> findOnBreak(UUID tenantId, Collection<UUID> employeeIds);

}
