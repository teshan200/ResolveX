package com.resolvex.org.employee;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Every query here is limited to one tenant, and to people who have not been removed. */
public interface EmployeeRepository extends JpaRepository<Employee, UUID> {

	List<Employee> findByTenantIdAndRemovedAtIsNull(UUID tenantId);

	List<Employee> findByTenantIdAndIdInAndRemovedAtIsNull(UUID tenantId, Collection<UUID> ids);

	Optional<Employee> findByIdAndTenantIdAndRemovedAtIsNull(UUID id, UUID tenantId);

	boolean existsByTenantIdAndEmailIgnoreCaseAndRemovedAtIsNull(UUID tenantId, String email);

	boolean existsByTenantIdAndEmailIgnoreCaseAndRemovedAtIsNullAndIdNot(UUID tenantId, String email, UUID id);

	List<Employee> findByTenantIdAndBranchIdAndStatusAndRemovedAtIsNull(UUID tenantId, UUID branchId,
			EmployeeStatus status);

	/** Pairs of branch id and number of people working there. */
	@Query("select e.branchId, count(e) from Employee e where e.tenantId = :tenantId and e.removedAt is null group by e.branchId")
	List<Object[]> countByBranch(UUID tenantId);

	/** Pairs of designation id and number of people holding it. */
	@Query("select e.designationId, count(e) from Employee e where e.tenantId = :tenantId and e.removedAt is null and e.designationId is not null group by e.designationId")
	List<Object[]> countByDesignation(UUID tenantId);

}
