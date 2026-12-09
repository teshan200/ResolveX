package com.resolvex.feedback.identity;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where org-service runs. */
@ConfigurationProperties(prefix = "resolvex.org-service")
public record OrgServiceProperties(String baseUrl) {

}
