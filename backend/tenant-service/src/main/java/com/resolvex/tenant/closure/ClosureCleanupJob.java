package com.resolvex.tenant.closure;

import java.time.Clock;
import java.time.LocalDate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Removes closure dates once their day is over in Sri Lanka. */
@Component
class ClosureCleanupJob {

	private static final Logger log = LoggerFactory.getLogger(ClosureCleanupJob.class);

	private final ClosureDateRepository closures;

	private final Clock clock;

	ClosureCleanupJob(ClosureDateRepository closures, Clock clock) {
		this.closures = closures;
		this.clock = clock;
	}

	/** Just after midnight, and at start-up in case the service was not running then. */
	@Scheduled(cron = "0 5 0 * * *", zone = "Asia/Colombo")
	@EventListener(ApplicationReadyEvent.class)
	@Transactional
	public void removePastDates() {
		int removed = this.closures.deleteBefore(LocalDate.ofInstant(this.clock.instant(), ClosureService.ZONE));
		if (removed > 0) {
			log.info("Removed {} past closure dates", removed);
		}
	}

}
