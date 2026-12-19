package com.resolvex.tenant.identity;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Gets and caches the access token this service uses to call Asgardeo as itself. Machine tokens are
 * limited on the free plan, so the same token is reused until shortly before it expires.
 */
@Component
public class AsgardeoTokenProvider {

	private static final Logger log = LoggerFactory.getLogger(AsgardeoTokenProvider.class);

	private static final Duration EXPIRY_MARGIN = Duration.ofSeconds(60);

	private static final ParameterizedTypeReference<Map<String, Object>> JSON_OBJECT = new ParameterizedTypeReference<>() {
	};

	private final AsgardeoApiProperties properties;

	private final RestClient restClient;

	private final Clock clock;

	private String token;

	private Instant expiresAt = Instant.MIN;

	public AsgardeoTokenProvider(AsgardeoApiProperties properties, RestClient.Builder restClientBuilder,
			Clock clock) {
		this.properties = properties;
		this.restClient = restClientBuilder.baseUrl(properties.baseUrl()).build();
		this.clock = clock;
	}

	public synchronized String accessToken() {
		Instant now = this.clock.instant();
		if (this.token == null || !now.isBefore(this.expiresAt.minus(EXPIRY_MARGIN))) {
			refresh(now);
		}
		return this.token;
	}

	private void refresh(Instant now) {
		if (isBlank(this.properties.clientId()) || isBlank(this.properties.clientSecret())) {
			throw new IdentityProviderUnavailableException(
					"The Asgardeo machine-to-machine credentials are not configured");
		}
		MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
		form.add("grant_type", "client_credentials");
		form.add("scope", String.join(" ", this.properties.scopes()));
		try {
			Map<String, Object> response = this.restClient.post()
				.uri("/oauth2/token")
				.headers((headers) -> headers.setBasicAuth(this.properties.clientId(),
						this.properties.clientSecret()))
				.contentType(MediaType.APPLICATION_FORM_URLENCODED)
				.body(form)
				.retrieve()
				.body(JSON_OBJECT);
			if (response == null || !(response.get("access_token") instanceof String accessToken)) {
				throw new IdentityProviderUnavailableException("Asgardeo returned no access token");
			}
			long lifetimeSeconds = (response.get("expires_in") instanceof Number seconds) ? seconds.longValue() : 300;
			this.token = accessToken;
			this.expiresAt = now.plusSeconds(lifetimeSeconds);
		}
		catch (RestClientResponseException ex) {
			log.error("Asgardeo refused the machine token request (HTTP {}). Check the client id, secret and scopes.",
					ex.getStatusCode().value());
			throw new IdentityProviderUnavailableException("Could not get a machine token from Asgardeo", ex);
		}
		catch (RestClientException ex) {
			throw new IdentityProviderUnavailableException("Could not reach Asgardeo", ex);
		}
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

}
