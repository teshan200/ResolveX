package com.resolvex.org.mybreak;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Every query here is limited to one tenant. */
public interface BreakRequestRepository extends JpaRepository<BreakRequest, UUID> {

	Optional<BreakRequest> findFirstByTenantIdAndEmployeeIdOrderByRequestedAtDesc(UUID tenantId, UUID employeeId);

}
