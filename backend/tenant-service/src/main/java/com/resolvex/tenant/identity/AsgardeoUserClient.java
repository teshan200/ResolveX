package com.resolvex.tenant.identity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/** Creates and deletes users through Asgardeo's SCIM 2.0 API, authenticated as our machine application. */
@Component
class AsgardeoUserClient implements IdentityUserClient {

	private static final Logger log = LoggerFactory.getLogger(AsgardeoUserClient.class);

	private static final String CORE_SCHEMA = "urn:ietf:params:scim:schemas:core:2.0:User";

	/** Where the custom {@code tenant_id} attribute lives in SCIM. Informational: we never trust it. */
	private static final String CUSTOM_SCHEMA = "urn:scim:schemas:extension:custom:User";

	private static final ParameterizedTypeReference<Map<String, Object>> JSON_OBJECT = new ParameterizedTypeReference<>() {
	};

	private final RestClient restClient;

	private final AsgardeoTokenProvider tokens;

	private final String userStoreDomain;

	AsgardeoUserClient(AsgardeoApiProperties properties, RestClient.Builder restClientBuilder,
			AsgardeoTokenProvider tokens) {
		this.restClient = restClientBuilder.baseUrl(properties.baseUrl()).build();
		this.tokens = tokens;
		this.userStoreDomain = properties.userStoreDomain();
	}

	@Override
	public String createUser(NewIdentityUser user) {
		try {
			Map<String, Object> created = this.restClient.post()
				.uri("/scim2/Users")
				.headers((headers) -> headers.setBearerAuth(this.tokens.accessToken()))
				.contentType(MediaType.APPLICATION_JSON)
				.body(toScimUser(user, this.userStoreDomain))
				.retrieve()
				.body(JSON_OBJECT);
			if (created == null || !(created.get("id") instanceof String id)) {
				throw new IdentityProviderUnavailableException("Asgardeo did not return the new user's id");
			}
			return id;
		}
		catch (RestClientResponseException ex) {
			throw translate(ex);
		}
		catch (RestClientException ex) {
			throw new IdentityProviderUnavailableException("Could not reach Asgardeo", ex);
		}
	}

	@Override
	public void setPassword(String userId, String password) {
		Map<String, Object> operation = new LinkedHashMap<>();
		operation.put("op", "replace");
		operation.put("value", Map.of("password", password));
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("schemas", List.of("urn:ietf:params:scim:api:messages:2.0:PatchOp"));
		body.put("Operations", List.of(operation));
		try {
			this.restClient.patch()
				.uri("/scim2/Users/{id}", userId)
				.headers((headers) -> headers.setBearerAuth(this.tokens.accessToken()))
				.contentType(MediaType.APPLICATION_JSON)
				.body(body)
				.retrieve()
				.toBodilessEntity();
		}
		catch (RestClientResponseException ex) {
			throw translate(ex);
		}
		catch (RestClientException ex) {
			throw new IdentityProviderUnavailableException("Could not reach Asgardeo", ex);
		}
	}

	@Override
	public void deleteUser(String userId) {
		try {
			this.restClient.delete()
				.uri("/scim2/Users/{id}", userId)
				.headers((headers) -> headers.setBearerAuth(this.tokens.accessToken()))
				.retrieve()
				.toBodilessEntity();
		}
		catch (RestClientResponseException ex) {
			if (ex.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
				return;
			}
			throw translate(ex);
		}
		catch (RestClientException ex) {
			throw new IdentityProviderUnavailableException("Could not reach Asgardeo", ex);
		}
	}

	private static Map<String, Object> toScimUser(NewIdentityUser user, String userStoreDomain) {
		Map<String, Object> name = new LinkedHashMap<>();
		name.put("givenName", user.givenName());
		if (user.familyName() != null && !user.familyName().isBlank()) {
			name.put("familyName", user.familyName());
		}
		Map<String, Object> email = new LinkedHashMap<>();
		email.put("primary", true);
		email.put("value", user.email());

		Map<String, Object> body = new LinkedHashMap<>();
		body.put("schemas", List.of(CORE_SCHEMA, CUSTOM_SCHEMA));
		boolean hasDomain = userStoreDomain != null && !userStoreDomain.isBlank();
		body.put("userName", hasDomain ? userStoreDomain + "/" + user.email() : user.email());
		body.put("password", user.password());
		body.put("name", name);
		body.put("emails", List.of(email));
		if (user.phone() != null && !user.phone().isBlank()) {
			List<Map<String, Object>> phones = new ArrayList<>();
			phones.add(Map.of("type", "mobile", "value", user.phone()));
			body.put("phoneNumbers", phones);
		}
		body.put(CUSTOM_SCHEMA, Map.of("tenant_id", user.tenantId().toString()));
		return body;
	}

	private RuntimeException translate(RestClientResponseException ex) {
		int status = ex.getStatusCode().value();
		if (status == HttpStatus.CONFLICT.value()) {
			return new IdentityUserAlreadyExistsException();
		}
		if (status == HttpStatus.BAD_REQUEST.value()) {
			return new IdentityRejectedException(detailOf(ex));
		}
		// Anything else (401/403 included) is our configuration or the provider's problem, not the user's.
		log.error("Asgardeo answered HTTP {} to a user request: {}", status, detailOf(ex));
		return new IdentityProviderUnavailableException("Asgardeo answered HTTP " + status, ex);
	}

	private static String detailOf(RestClientResponseException ex) {
		try {
			Map<String, Object> body = ex.getResponseBodyAs(JSON_OBJECT);
			if (body != null && body.get("detail") instanceof String detail) {
				return detail;
			}
		}
		catch (RuntimeException ignored) {
			// The error body was not JSON; fall through.
		}
		return "no detail";
	}

}
