package com.resolvex.sla.policy;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.sla.identity.Caller;
import com.resolvex.sla.policy.SlaPolicyResponses.PolicySet;

/** SLA policies of the caller's company. Only tenant administrators reach this (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/sla-policies")
class SlaPolicyController {

	private final SlaPolicyService service;

	SlaPolicyController(SlaPolicyService service) {
		this.service = service;
	}

	@GetMapping
	PolicySet get(@AuthenticationPrincipal Caller caller) {
		return this.service.policies(caller.tenantId());
	}

	/** Saves all four priorities at once. */
	@PutMapping
	PolicySet save(@AuthenticationPrincipal Caller caller,
			@RequestBody(required = false) SlaPolicyRequests.Save request) {
		return this.service.save(caller.tenantId(), caller.subject(), (request != null) ? request.policies() : null);
	}

}
