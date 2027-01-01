package com.resolvex.ticket.identity;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where tenant-service runs, and how long an answer about a caller is reused. */
@ConfigurationProperties(prefix = "resolvex.tenant-service")
public record TenantServiceProperties(String baseUrl, Duration cacheTtl) {

}
