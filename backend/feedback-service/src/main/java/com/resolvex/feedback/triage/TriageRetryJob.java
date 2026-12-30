package com.resolvex.feedback.triage;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Picks up submissions that could not be classified when they arrived, for example while ai-service was down. It runs
 * inside feedback-service; with several instances, this would need a lock so that two do not take the same one.
 */
@Configuration
@EnableScheduling
class TriageRetryJob {

	private final TriageService triage;

	TriageRetryJob(TriageService triage) {
		this.triage = triage;
	}

	@Scheduled(fixedDelayString = "${resolvex.triage.retry-every}",
			initialDelayString = "${resolvex.triage.retry-every}")
	void run() {
		this.triage.retryDue();
	}

}
