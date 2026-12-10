package com.resolvex.org.mybreak;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.repository.Repository;

import com.resolvex.org.employee.Employee;

/** Finds the employee record of a signed-in staff member, in their own company and not removed. */
public interface StaffLookup extends Repository<Employee, UUID> {

	Optional<Employee> findFirstByTenantIdAndEmailIgnoreCaseAndBranchManagerFalseAndRemovedAtIsNull(UUID tenantId,
			String email);

}
