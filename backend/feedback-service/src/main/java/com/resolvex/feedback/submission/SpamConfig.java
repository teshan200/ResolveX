package com.resolvex.feedback.submission;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(SpamProperties.class)
class SpamConfig {

	@Bean
	DuplicateGuard duplicateGuard(Clock clock, SpamProperties properties) {
		return new DuplicateGuard(clock, properties.duplicateWindow());
	}

}
