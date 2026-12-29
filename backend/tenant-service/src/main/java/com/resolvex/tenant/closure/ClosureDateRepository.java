package com.resolvex.tenant.closure;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Every lookup is by company, so one company can never reach another's dates. */
interface ClosureDateRepository extends JpaRepository<ClosureDate, UUID> {

	List<ClosureDate> findByTenantIdOrderByDate(UUID tenantId);

	Optional<ClosureDate> findByIdAndTenantId(UUID id, UUID tenantId);

	boolean existsByTenantIdAndDate(UUID tenantId, LocalDate date);

}
