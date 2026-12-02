package com.resolvex.org.branch;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.org.branch.BranchResponses.BranchDetail;
import com.resolvex.org.branch.BranchResponses.BranchList;
import com.resolvex.org.branch.BranchResponses.BranchView;
import com.resolvex.org.identity.Caller;

/** Branches of the caller's company. Only tenant administrators reach this (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/branches")
class BranchController {

	private final BranchService service;

	BranchController(BranchService service) {
		this.service = service;
	}

	@GetMapping
	BranchList list(@AuthenticationPrincipal Caller caller, @RequestParam(required = false) String search,
			@RequestParam(defaultValue = "All") String status, @RequestParam(defaultValue = "any") String manager,
			@RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "6") int pageSize) {
		return this.service.list(caller.tenantId(), search, status, manager, page, pageSize);
	}

	@GetMapping("/{id}")
	BranchDetail detail(@AuthenticationPrincipal Caller caller, @PathVariable String id) {
		return this.service.detail(caller.tenantId(), id);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	BranchView create(@AuthenticationPrincipal Caller caller, @RequestBody BranchRequests.Create request) {
		return this.service.create(caller.tenantId(), request);
	}

	@PatchMapping("/{id}")
	BranchView update(@AuthenticationPrincipal Caller caller, @PathVariable String id,
			@RequestBody BranchRequests.Update request) {
		return this.service.update(caller.tenantId(), id, request);
	}

}
