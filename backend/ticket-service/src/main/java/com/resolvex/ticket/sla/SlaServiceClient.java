package com.resolvex.ticket.sla;

import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Asks sla-service for a company's targets. Throws a runtime exception when it cannot answer. */
@Component
public class SlaServiceClient {

	private final RestClient client;

	private final String internalApiKey;

	public SlaServiceClient(RestClient.Builder builder, @Value("${resolvex.sla-service.base-url}") String baseUrl,
			@Value("${resolvex.internal.api-key}") String internalApiKey) {
		this.client = builder.baseUrl(baseUrl).build();
		this.internalApiKey = internalApiKey;
	}

	/** sla-service writes a priority as "High" where this service says HIGH. */
	public SlaPolicy policy(UUID tenantId, String priority) {
		PolicySet set = this.client.get()
			.uri("/internal/v1/tenants/{tenantId}/sla-policies", tenantId)
			.header("X-Internal-Key", this.internalApiKey)
			.retrieve()
			.body(PolicySet.class);
		if (set == null || set.policies() == null) {
			throw new IllegalStateException("sla-service gave no policies");
		}
		return set.policies()
			.stream()
			.filter((policy) -> priority.equalsIgnoreCase(policy.priority()))
			.findFirst()
			.orElseThrow(() -> new IllegalStateException("sla-service has no policy for " + priority));
	}

	private record PolicySet(List<SlaPolicy> policies) {
	}

}
