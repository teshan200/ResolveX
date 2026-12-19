package com.resolvex.feedback.identity;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import com.resolvex.feedback.common.ApiException;

/**
 * Asks org-service ({@code GET /api/v1/my-branch}) which branch the signed-in branch manager runs. Branches belong
 * to org-service, so this service never reads the org database: it asks, and keeps only the branch id and name.
 * The caller's own token is passed on, so org-service decides who they are and which company they belong to.
 */
@Component
public class OrgServiceClient {

	private static final Logger log = LoggerFactory.getLogger(OrgServiceClient.class);

	static final String NOT_A_MANAGER = "You are not the manager of a branch";

	private final RestClient client;

	public OrgServiceClient(RestClient.Builder builder, OrgServiceProperties properties) {
		this.client = builder.baseUrl(properties.baseUrl()).build();
	}

	/** A branch as org-service describes it. {@code status} is Active or Inactive. */
	public record MyBranch(String id, String name, String status) {

		public boolean active() {
			return "Active".equals(this.status);
		}

	}

	/**
	 * The branch the token's owner manages. 403 when they manage none; 503 when org-service cannot answer.
	 */
	public MyBranch myBranch(String accessToken) {
		try {
			MyBranch branch = this.client.get()
				.uri("/api/v1/my-branch")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
				.retrieve()
				.body(MyBranch.class);
			if (branch == null || branch.id() == null) {
				throw new IllegalStateException("Empty answer from org-service");
			}
			return branch;
		}
		catch (HttpClientErrorException.NotFound | HttpClientErrorException.Forbidden ex) {
			throw ApiException.of(403, NOT_A_MANAGER, java.util.Map.of());
		}
		catch (RuntimeException ex) {
			// Never log the token.
			log.error("Could not ask org-service for the caller's branch: {}", ex.toString());
			throw ApiException.serviceUnavailable("The branch service is not available. Try again in a moment.");
		}
	}

}
