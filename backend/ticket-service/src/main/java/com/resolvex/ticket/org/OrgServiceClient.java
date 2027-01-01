package com.resolvex.ticket.org;

import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import com.resolvex.ticket.common.ApiException;

/**
 * Asks org-service who works in a branch, and who the signed-in employee is. This service never reads the org
 * database. Every method throws a runtime exception when org-service cannot answer; an empty answer always means
 * there really is nobody.
 */
@Component
public class OrgServiceClient {

	private static final Logger log = LoggerFactory.getLogger(OrgServiceClient.class);

	private static final String KEY_HEADER = "X-Internal-Key";

	private final RestClient client;

	private final String internalApiKey;

	public OrgServiceClient(RestClient.Builder builder, @Value("${resolvex.org-service.base-url}") String baseUrl,
			@Value("${resolvex.internal.api-key}") String internalApiKey) {
		this.client = builder.baseUrl(baseUrl).build();
		this.internalApiKey = internalApiKey;
	}

	/**
	 * The employee behind a staff member's own token. 404 when they have no employee record; 503 when org-service
	 * cannot answer.
	 */
	public Person me(String accessToken) {
		try {
			MyProfile profile = this.client.get()
				.uri("/api/v1/my-profile")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
				.retrieve()
				.body(MyProfile.class);
			if (profile == null || profile.id() == null) {
				throw new IllegalStateException("org-service did not say who the employee is");
			}
			return new Person(profile.id(), profile.fullName());
		}
		catch (HttpClientErrorException.NotFound ex) {
			throw ApiException.notFound("We couldn't find your employee record.");
		}
		catch (RuntimeException ex) {
			// Never log the token.
			log.error("Could not ask org-service who the employee is: {}", ex.toString());
			throw ApiException.serviceUnavailable("Your tickets are not available right now. Try again in a moment.");
		}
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

	private record MyProfile(UUID id, String fullName) {
	}

	private record Available(List<Person> employees) {
	}

}
