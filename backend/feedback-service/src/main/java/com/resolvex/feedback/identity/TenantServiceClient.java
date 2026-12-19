package com.resolvex.feedback.identity;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Asks tenant-service ({@code GET /api/v1/me}) who a verified token belongs to. This service never reads the
 * tenant database: tenant-service owns users, tenants and roles. Answers are reused for a short time so that
 * every request does not cost a second call; a role change therefore takes effect within the cache time.
 */
@Component
public class TenantServiceClient {

	private static final Logger log = LoggerFactory.getLogger(TenantServiceClient.class);

	private static final int MAX_CACHED = 2000;

	private final RestClient client;

	private final TenantServiceProperties properties;

	private final Clock clock;

	private final Map<String, Cached> cache = new ConcurrentHashMap<>();

	public TenantServiceClient(RestClient.Builder builder, TenantServiceProperties properties, Clock clock) {
		this.client = builder.baseUrl(properties.baseUrl()).build();
		this.properties = properties;
		this.clock = clock;
	}

	/** The caller behind this token. Throws {@link IdentityUnavailableException} when tenant-service cannot answer. */
	public Caller whoIs(String subject, String accessToken) {
		Instant now = this.clock.instant();
		Cached cached = this.cache.get(subject);
		if (cached != null && now.isBefore(cached.expiresAt())) {
			return cached.caller();
		}
		Caller caller = fetch(accessToken);
		if (this.cache.size() >= MAX_CACHED) {
			this.cache.clear();
		}
		this.cache.put(subject, new Cached(caller, now.plus(this.properties.cacheTtl())));
		return caller;
	}

	private Caller fetch(String accessToken) {
		try {
			Me me = this.client.get()
				.uri("/api/v1/me")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
				.retrieve()
				.body(Me.class);
			if (me == null) {
				throw new IllegalStateException("Empty answer from tenant-service");
			}
			UUID tenantId = (me.tenant() != null) ? me.tenant().id() : null;
			return new Caller(me.subject(), me.email(), me.name(), tenantId, me.role(), me.enabled());
		}
		catch (RuntimeException ex) {
			// Never log the token. A 401 from tenant-service lands here too and is also reported as unavailable.
			log.error("Could not ask tenant-service who the caller is: {}", ex.toString());
			throw new IdentityUnavailableException("tenant-service is not available", ex);
		}
	}

	private record Cached(Caller caller, Instant expiresAt) {
	}

	/** The part of the tenant-service answer to /me that we use. */
	private record Me(String subject, String email, String name, boolean registered, boolean enabled, String role,
			TenantInfo tenant) {
	}

	private record TenantInfo(UUID id, String name, String status) {
	}

}
