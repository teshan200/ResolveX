package com.resolvex.ticket.org;

import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Asks org-service who works in a branch. This service never reads the org database. Every method throws a runtime
 * exception when org-service cannot answer; an empty answer always means there really is nobody.
 */
@Component
public class OrgServiceClient {

	private static final String KEY_HEADER = "X-Internal-Key";

	private final RestClient client;

	private final String internalApiKey;

	public OrgServiceClient(RestClient.Builder builder, @Value("${resolvex.org-service.base-url}") String baseUrl,
			@Value("${resolvex.internal.api-key}") String internalApiKey) {
		this.client = builder.baseUrl(baseUrl).build();
		this.internalApiKey = internalApiKey;
	}

	/** The active holders of a designation in a branch who are not on a break. */
	public List<Person> available(UUID tenantId, UUID branchId, String designation) {
		Available answer = this.client.get()
			.uri("/internal/v1/tenants/{tenantId}/branches/{branchId}/available-employees?designation={designation}",
					tenantId, branchId, designation)
			.header(KEY_HEADER, this.internalApiKey)
			.retrieve()
			.body(Available.class);
		if (answer == null || answer.employees() == null) {
			throw new IllegalStateException("org-service did not say who is available");
		}
		return answer.employees();
	}

	public BranchHierarchy hierarchy(UUID tenantId, UUID branchId) {
		BranchHierarchy answer = this.client.get()
			.uri("/internal/v1/tenants/{tenantId}/branches/{branchId}/routing-hierarchy", tenantId, branchId)
			.header(KEY_HEADER, this.internalApiKey)
			.retrieve()
			.body(BranchHierarchy.class);
		if (answer == null || answer.levels() == null) {
			throw new IllegalStateException("org-service did not give the hierarchy");
		}
		return answer;
	}

	private record Available(List<Person> employees) {
	}

}
