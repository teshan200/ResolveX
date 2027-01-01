package com.resolvex.org.routing;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal, for triage and for assigning complaints. There is no signed-in user here (a customer's feedback starts
 * it), so the company is named in the path by the calling service, which knows it from the QR code.
 */
@RestController
public class RoutingController {

	private final RoutingService routing;

	public RoutingController(RoutingService routing) {
		this.routing = routing;
	}

	@GetMapping("/internal/v1/tenants/{tenantId}/branches/{branchId}/routing-hierarchy")
	public RoutingHierarchy routingHierarchy(@PathVariable UUID tenantId, @PathVariable UUID branchId) {
		return this.routing.forBranch(tenantId, branchId);
	}

	@GetMapping("/internal/v1/tenants/{tenantId}/branches/{branchId}/available-employees")
	public AvailableEmployees availableEmployees(@PathVariable UUID tenantId, @PathVariable UUID branchId,
			@RequestParam String designation) {
		return this.routing.available(tenantId, branchId, designation);
	}

}
