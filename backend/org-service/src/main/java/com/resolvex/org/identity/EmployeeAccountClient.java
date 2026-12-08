package com.resolvex.org.identity;

import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.resolvex.org.common.ApiException;

/**
 * Asks tenant-service to create, update or delete the sign-in account of an employee. tenant-service owns accounts
 * and the identity provider; this service only says which employee it means. The administrator's own token is passed
 * on, so tenant-service decides the company and checks the role itself.
 */
@Component
public class EmployeeAccountClient {

	private static final Logger log = LoggerFactory.getLogger(EmployeeAccountClient.class);

	private static final String UNAVAILABLE = "We couldn't set up the employee's sign-in account right now. Please try again.";

	private static final ParameterizedTypeReference<Map<String, Object>> JSON_OBJECT = new ParameterizedTypeReference<>() {
	};

	private final RestClient client;

	public EmployeeAccountClient(RestClient.Builder builder, TenantServiceProperties properties) {
		this.client = builder.baseUrl(properties.baseUrl()).build();
	}

	/** Makes sure the employee has an account with these details ({@code role}: BRANCH_MANAGER or STAFF). */
	public void save(UUID employeeId, String name, String email, String role) {
		try {
			this.client.put()
				.uri("/api/v1/employee-accounts/{id}", employeeId)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + currentToken())
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("name", name, "email", email, "role", role))
				.retrieve()
				.toBodilessEntity();
		}
		catch (RestClientResponseException ex) {
			throw translate(ex);
		}
		catch (RuntimeException ex) {
			log.error("Could not reach tenant-service to save an employee account: {}", ex.toString());
			throw ApiException.serviceUnavailable(UNAVAILABLE);
		}
	}

	/** Deletes the account. An employee without one is not an error. */
	public void remove(UUID employeeId) {
		try {
			this.client.delete()
				.uri("/api/v1/employee-accounts/{id}", employeeId)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + currentToken())
				.retrieve()
				.toBodilessEntity();
		}
		catch (RestClientResponseException ex) {
			throw translate(ex);
		}
		catch (RuntimeException ex) {
			log.error("Could not reach tenant-service to remove an employee account: {}", ex.toString());
			throw ApiException.serviceUnavailable(UNAVAILABLE);
		}
	}

	/** What tenant-service refused (a taken email, a bad detail) is shown as it is; anything else is "try again". */
	private ApiException translate(RestClientResponseException ex) {
		int status = ex.getStatusCode().value();
		if (status == 400 || status == 409) {
			try {
				Map<String, Object> body = ex.getResponseBodyAs(JSON_OBJECT);
				Map<String, String> errors = new java.util.LinkedHashMap<>();
				if (body != null && body.get("errors") instanceof Map<?, ?> fields) {
					fields.forEach((key, value) -> errors.put(String.valueOf(key), String.valueOf(value)));
				}
				String message = (body != null && body.get("message") instanceof String text) ? text : "The change was refused";
				return ApiException.of(status, message, errors);
			}
			catch (RuntimeException ignored) {
				// The error body was not JSON; fall through.
			}
		}
		log.error("tenant-service answered HTTP {} to an employee account request", status);
		return ApiException.serviceUnavailable(UNAVAILABLE);
	}

	private static String currentToken() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication != null && authentication.getCredentials() instanceof Jwt jwt) {
			return jwt.getTokenValue();
		}
		throw new IllegalStateException("There is no signed-in caller for this request");
	}

}
