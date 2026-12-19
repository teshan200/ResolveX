package com.resolvex.org.hierarchy;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Every query here is limited to one tenant. */
public interface HierarchyLevelRepository extends JpaRepository<HierarchyLevel, UUID> {

	List<HierarchyLevel> findByTenantIdOrderByNumberAsc(UUID tenantId);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("delete from HierarchyLevel l where l.tenantId = :tenantId")
	void deleteAllForTenant(UUID tenantId);

}
