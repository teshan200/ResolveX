package com.resolvex.feedback.ratelimit;

import java.time.Clock;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.databind.json.JsonMapper;

@Configuration
@EnableConfigurationProperties(RateLimitProperties.class)
class RateLimitConfig {

	@Bean
	@ConditionalOnProperty(prefix = "resolvex.rate-limit", name = "enabled", havingValue = "true", matchIfMissing = true)
	RateLimiter rateLimiter(Clock clock, RateLimitProperties properties) {
		return new RateLimiter(clock, properties.longestWindow());
	}

	@Bean
	@ConditionalOnProperty(prefix = "resolvex.rate-limit", name = "enabled", havingValue = "true", matchIfMissing = true)
	PublicRateLimitFilter publicRateLimitFilter(RateLimiter limiter, RateLimitProperties properties, JsonMapper json) {
		return new PublicRateLimitFilter(limiter, properties, json);
	}

}
