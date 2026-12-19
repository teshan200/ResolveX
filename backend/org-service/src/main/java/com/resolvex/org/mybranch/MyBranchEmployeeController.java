package com.resolvex.org.mybranch;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.org.common.ApiException;
import com.resolvex.org.employee.EmployeeResponses.EmployeeList;
import com.resolvex.org.employee.EmployeeResponses.EmployeeView;
import com.resolvex.org.employee.EmployeeResponses.Profile;
import com.resolvex.org.employee.EmployeeService;
import com.resolvex.org.hierarchy.HierarchyDto;
import com.resolvex.org.hierarchy.HierarchyService;
import com.resolvex.org.identity.Caller;

/**
 * The employees of a branch manager's own branch. No request names a branch: it always comes from who is signed in,
 * so another branch cannot be asked for. Only branch managers reach this (see SecurityConfig).
 */
@RestController
@RequestMapping("/api/v1/my-branch")
class MyBranchEmployeeController {

	private final MyBranchService branch;

	private final EmployeeService employees;

	private final HierarchyService hierarchy;

	MyBranchEmployeeController(MyBranchService branch, EmployeeService employees, HierarchyService hierarchy) {
		this.branch = branch;
		this.employees = employees;
		this.hierarchy = hierarchy;
	}

	@GetMapping("/employees")
	EmployeeList list(@AuthenticationPrincipal Caller caller, @RequestParam(required = false) String search,
			@RequestParam(defaultValue = "All") String designation, @RequestParam(defaultValue = "All") String level,
			@RequestParam(defaultValue = "All") String status, @RequestParam(required = false) String sort,
			@RequestParam(defaultValue = "asc") String direction, @RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "9") int pageSize) {
		return this.employees.listStaff(caller.tenantId(), search, ownBranchId(caller), designation, level, status, sort,
				direction, page, pageSize);
	}

	@GetMapping("/employees/{id}/profile")
	Profile profile(@AuthenticationPrincipal Caller caller, @PathVariable String id) {
		String branchId = ownBranchId(caller);
		Profile profile = this.employees.profile(caller.tenantId(), id);
		// Someone at another branch gets the same answer as someone who does not exist.
		if (!branchId.equals(profile.employee().branchId())) {
			throw ApiException.notFound("Employee not found");
		}
		return profile;
	}

	/** Adds a staff member to the manager's own branch and invites them. It cannot add a Branch Manager. */
	@PostMapping("/employees")
	@ResponseStatus(HttpStatus.CREATED)
	EmployeeView add(@AuthenticationPrincipal Caller caller, @RequestBody NewStaff request) {
		return this.employees.addStaff(caller.tenantId(), ownBranchId(caller), request.name(), request.email(),
				request.designation(), request.status());
	}

	/** The designations that can be given to a new employee, grouped by hierarchy level. */
	@GetMapping("/designations")
	HierarchyDto.Eligible designations(@AuthenticationPrincipal Caller caller) {
		ownBranchId(caller);
		return this.hierarchy.eligible(caller.tenantId());
	}

	/** There is deliberately no branch and no Branch Manager choice here; anything else sent is ignored. */
	record NewStaff(String name, String email, String designation, String status) {
	}

	private String ownBranchId(Caller caller) {
		return this.branch.find(caller.tenantId(), caller.email()).id();
	}

}
