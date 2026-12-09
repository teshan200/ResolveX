package com.resolvex.org.mybranch;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.repository.Repository;

import com.resolvex.org.employee.Employee;

/**
 * Finds the employee record of a signed-in branch manager. Limited to one tenant, as every query here must be,
 * and to people who have not been removed.
 */
interface MyBranchLookup extends Repository<Employee, UUID> {

	Optional<Employee> findFirstByTenantIdAndEmailIgnoreCaseAndBranchManagerTrueAndRemovedAtIsNull(UUID tenantId,
			String email);

}
