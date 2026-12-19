package com.resolvex.org.mybranch;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.org.branch.Branch;
import com.resolvex.org.branch.BranchRepository;
import com.resolvex.org.common.ApiException;
import com.resolvex.org.employee.Employee;

/**
 * The branch of a signed-in branch manager. Which branch it is comes from our own employee records (the person's
 * sign-in email), never from the request, and only within the caller's own company.
 */
@Service
public class MyBranchService {

	static final String NOT_A_MANAGER = "You are not the manager of a branch";

	private final MyBranchLookup managers;

	private final BranchRepository branches;

	public MyBranchService(MyBranchLookup managers, BranchRepository branches) {
		this.managers = managers;
		this.branches = branches;
	}

	@Transactional(readOnly = true)
	public MyBranch find(UUID tenantId, String email) {
		if (email == null || email.isBlank()) {
			throw ApiException.notFound(NOT_A_MANAGER);
		}
		Employee manager = this.managers
			.findFirstByTenantIdAndEmailIgnoreCaseAndBranchManagerTrueAndRemovedAtIsNull(tenantId, email.strip())
			.orElseThrow(() -> ApiException.notFound(NOT_A_MANAGER));
		Branch branch = this.branches.findByIdAndTenantId(manager.getBranchId(), tenantId)
			.orElseThrow(() -> ApiException.notFound(NOT_A_MANAGER));
		return new MyBranch(branch.getId().toString(), branch.getName(), branch.getStatus().label());
	}

}
