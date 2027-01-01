package com.resolvex.feedback.triage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where ai-service and ticket-service run, and the key our services show each other. The key is a secret: only in .env. */
@ConfigurationProperties(prefix = "resolvex.triage")
public record TriageProperties(String aiServiceUrl, String ticketServiceUrl, String internalApiKey) {

}
