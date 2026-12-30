package com.resolvex.feedback.triage;

import java.util.UUID;

import org.springframework.web.client.RestClient;

/** Asks org-service who works at which level in a branch. The company comes from the QR code, never the customer. */
public class RoutingClient {

	static final String KEY_HEADER = "X-Internal-Key";

	private final RestClient client;

	private final String internalApiKey;

	RoutingClient(RestClient client, String internalApiKey) {
		this.client = client;
		this.internalApiKey = internalApiKey;
	}

	public RoutingHierarchy forBranch(UUID tenantId, UUID branchId) {
		RoutingHierarchy hierarchy;
		try {
			hierarchy = this.client.get()
				.uri("/internal/v1/tenants/{tenantId}/branches/{branchId}/routing-hierarchy", tenantId, branchId)
				.header(KEY_HEADER, this.internalApiKey)
				.retrieve()
				.body(RoutingHierarchy.class);
		}
		catch (RuntimeException ex) {
			throw new TriageUnavailableException("org-service could not give the hierarchy", ex);
		}
		if (hierarchy == null || hierarchy.levels() == null || hierarchy.levels().isEmpty()) {
			throw new TriageUnavailableException("org-service gave an empty hierarchy");
		}
		return hierarchy;
	}

}
