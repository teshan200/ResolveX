package com.resolvex.org.hierarchy;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.org.identity.Caller;

/** The hierarchy of the caller's company. Only tenant administrators reach this (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/hierarchy")
class HierarchyController {

	private final HierarchyService service;

	HierarchyController(HierarchyService service) {
		this.service = service;
	}

	@GetMapping
	HierarchyDto get(@AuthenticationPrincipal Caller caller) {
		return this.service.get(caller.tenantId());
	}

	@GetMapping("/eligible")
	HierarchyDto.Eligible eligible(@AuthenticationPrincipal Caller caller) {
		return this.service.eligible(caller.tenantId());
	}

	@PutMapping
	HierarchyDto save(@AuthenticationPrincipal Caller caller, @RequestBody HierarchyDto request) {
		return this.service.save(caller.tenantId(), request);
	}

}
