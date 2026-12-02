package com.resolvex.org.hierarchy;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Every query here is limited to one tenant. */
public interface DesignationRepository extends JpaRepository<Designation, UUID> {

	List<Designation> findByTenantId(UUID tenantId);

	long countByTenantId(UUID tenantId);

}
