package com.resolvex.tenant.closure;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Every lookup is by company, so one company can never reach another's dates. */
interface ClosureDateRepository extends JpaRepository<ClosureDate, UUID> {

	List<ClosureDate> findByTenantIdAndDateGreaterThanEqualOrderByDate(UUID tenantId, LocalDate from);

	Optional<ClosureDate> findByIdAndTenantId(UUID id, UUID tenantId);

	boolean existsByTenantIdAndDate(UUID tenantId, LocalDate date);

	/** For every company. The closed periods go with their date (ON DELETE CASCADE). */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("delete from ClosureDate c where c.date < :today")
	int deleteBefore(LocalDate today);

}
