package com.resolvex.sla.policy;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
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

}
