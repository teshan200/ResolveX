package com.resolvex.org.myprofile;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.resolvex.org.branch.Branch;
import com.resolvex.org.branch.BranchRepository;
import com.resolvex.org.common.ApiException;
import com.resolvex.org.employee.Employee;
import com.resolvex.org.hierarchy.Designation;
import com.resolvex.org.hierarchy.DesignationRepository;
import com.resolvex.org.identity.Caller;
import com.resolvex.org.mybreak.StaffLookup;

/** Who the signed-in staff member is in their company. Everything is looked up within their own tenant. */
@Service
class MyProfileService {

	private final StaffLookup staff;

	private final BranchRepository branches;

	private final DesignationRepository designations;

	MyProfileService(StaffLookup staff, BranchRepository branches, DesignationRepository designations) {
		this.staff = staff;
		this.branches = branches;
		this.designations = designations;
	}

	MyProfile find(Caller caller) {
		Employee employee = this.staff
			.findFirstByTenantIdAndEmailIgnoreCaseAndBranchManagerFalseAndRemovedAtIsNull(caller.tenantId(),
					caller.email())
			.orElseThrow(() -> ApiException.notFound("We couldn't find your employee record."));
		Optional<Designation> designation = this.designations.findByTenantId(caller.tenantId())
			.stream()
			.filter((candidate) -> candidate.getId().equals(employee.getDesignationId()))
			.findFirst();
		return new MyProfile(employee.getId(), employee.getFullName(),
				designation.map(Designation::getName).orElse(null),
				designation.map(Designation::getLevelNumber).orElse(null),
				this.branches.findByIdAndTenantId(employee.getBranchId(), caller.tenantId())
					.map(Branch::getName)
					.orElse(null));
	}

	/** {@code designation} and {@code level} are null when none is set or it is not in the hierarchy. */
	record MyProfile(UUID id, String fullName, String designation, Integer level, String branchName) {
	}

}
