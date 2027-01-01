package com.resolvex.sla.policy;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.sla.policy.SlaPolicyResponses.PolicySet;

/**
 * Internal and read-only, for the services that run a complaint's timers. A timer has no signed-in user, so the
 * calling service names the company in the path. Changing a policy stays with the Tenant Admin.
 */
@RestController
class InternalSlaPolicyController {

	private final SlaPolicyService service;

	InternalSlaPolicyController(SlaPolicyService service) {
		this.service = service;
	}

	@GetMapping("/internal/v1/tenants/{tenantId}/sla-policies")
	PolicySet get(@PathVariable UUID tenantId) {
		return this.service.policies(tenantId);
	}

}
