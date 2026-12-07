package com.resolvex.org.employee;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.org.employee.EmployeeResponses.BranchOption;
import com.resolvex.org.employee.EmployeeResponses.EmployeeList;
import com.resolvex.org.employee.EmployeeResponses.EmployeeView;
import com.resolvex.org.employee.EmployeeResponses.Profile;
import com.resolvex.org.identity.Caller;

/** Employees of the caller's company. Only tenant administrators reach this (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1")
class EmployeeController {

	private final EmployeeService service;

	EmployeeController(EmployeeService service) {
		this.service = service;
	}

	@GetMapping("/employees")
	EmployeeList list(@AuthenticationPrincipal Caller caller, @RequestParam(required = false) String search,
			@RequestParam(defaultValue = "All") String branchId, @RequestParam(defaultValue = "All") String designation,
			@RequestParam(defaultValue = "All") String level, @RequestParam(defaultValue = "All") String status,
			@RequestParam(required = false) String sort, @RequestParam(defaultValue = "asc") String direction,
			@RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "9") int pageSize) {
		return this.service.list(caller.tenantId(), search, branchId, designation, level, status, sort, direction, page,
				pageSize);
	}

	@GetMapping("/employees/{id}")
	EmployeeView get(@AuthenticationPrincipal Caller caller, @PathVariable String id) {
		return this.service.get(caller.tenantId(), id);
	}

	@GetMapping("/employees/{id}/profile")
	Profile profile(@AuthenticationPrincipal Caller caller, @PathVariable String id) {
		return this.service.profile(caller.tenantId(), id);
	}

	@PostMapping("/employees")
	@ResponseStatus(HttpStatus.CREATED)
	EmployeeView create(@AuthenticationPrincipal Caller caller, @RequestBody EmployeeRequests.Create request) {
		return this.service.create(caller.tenantId(), request);
	}

	@PatchMapping("/employees/{id}")
	EmployeeView update(@AuthenticationPrincipal Caller caller, @PathVariable String id,
			@RequestBody EmployeeRequests.Update request) {
		return this.service.update(caller.tenantId(), id, request);
	}

	@DeleteMapping("/employees/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void remove(@AuthenticationPrincipal Caller caller, @PathVariable String id) {
		this.service.remove(caller.tenantId(), id);
	}

	/** The Branch dropdown on the employee forms. */
	@GetMapping("/branch-options")
	List<BranchOption> branchOptions(@AuthenticationPrincipal Caller caller) {
		return this.service.branchOptions(caller.tenantId());
	}

}
