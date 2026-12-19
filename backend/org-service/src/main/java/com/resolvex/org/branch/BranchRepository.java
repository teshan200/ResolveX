package com.resolvex.org.branch;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Every query here is limited to one tenant. Never add a query that is not. */
public interface BranchRepository extends JpaRepository<Branch, UUID>, JpaSpecificationExecutor<Branch> {

	Optional<Branch> findByIdAndTenantId(UUID id, UUID tenantId);

	boolean existsByTenantIdAndNameIgnoreCase(UUID tenantId, String name);

	boolean existsByTenantIdAndNameIgnoreCaseAndIdNot(UUID tenantId, String name, UUID id);

	long countByTenantId(UUID tenantId);

	long countByTenantIdAndStatus(UUID tenantId, BranchStatus status);

	long countByTenantIdAndManagerEmployeeIdIsNull(UUID tenantId);

}
