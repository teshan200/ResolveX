package com.resolvex.sla.policy;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Every query takes the tenant id, so one company never sees another's policies. */
public interface SlaPolicyRepository extends JpaRepository<SlaPolicy, SlaPolicyId> {

	List<SlaPolicy> findByTenantId(UUID tenantId);

	/** Adds a row only if it is not there yet, so it never overwrites an edit or fails when two requests race. */
	@Modifying
	@Query(value = """
			INSERT INTO sla_policies (tenant_id, priority, acknowledge_minutes, resolve_minutes, warn_at_percent)
			VALUES (:tenantId, :priority, :acknowledge, :resolve, :warnAt)
			ON CONFLICT (tenant_id, priority) DO NOTHING
			""", nativeQuery = true)
	void insertIfAbsent(@Param("tenantId") UUID tenantId, @Param("priority") String priority,
			@Param("acknowledge") int acknowledgeMinutes, @Param("resolve") int resolveMinutes,
			@Param("warnAt") int warnAtPercent);

}
