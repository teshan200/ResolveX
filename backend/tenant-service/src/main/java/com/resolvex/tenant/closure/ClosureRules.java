package com.resolvex.tenant.closure;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import com.resolvex.tenant.common.ApiException;

/** What makes a closure date acceptable. */
final class ClosureRules {

	static final int MAX_PERIODS = 6;

	private ClosureRules() {
	}

	/**
	 * Throws a 400 for the first thing wrong.
	 *
	 * @param now the current date and time in Sri Lanka
	 * @param saved the periods the entry already has on this date; they may stay after they have ended
	 */
	static void check(ClosureDetails details, LocalDateTime now, List<ClosurePeriod> saved) {
		LocalDate today = now.toLocalDate();
		if (details.date().isBefore(today)) {
			throw invalid("date", "Choose today or a later date");
		}
		List<ClosurePeriod> periods = details.periods();
		if (details.allDay()) {
			if (!periods.isEmpty()) {
				throw invalid("periods", "A date closed all day takes no times");
			}
			return;
		}
		if (periods.isEmpty()) {
			throw invalid("periods", "Add the closed times, or close the entire day");
		}
		if (periods.size() > MAX_PERIODS) {
			throw invalid("periods", "Use at most " + MAX_PERIODS + " closed periods");
		}
		ClosurePeriod previous = null;
		for (ClosurePeriod period : periods.stream().sorted(Comparator.comparing(ClosurePeriod::from)).toList()) {
			if (!period.to().isAfter(period.from())) {
				throw invalid("periods", "Each period must end after it starts");
			}
			if (previous != null && period.from().isBefore(previous.to())) {
				throw invalid("periods", "The periods overlap");
			}
			if (details.date().equals(today) && !period.to().isAfter(now.toLocalTime()) && !saved.contains(period)) {
				throw invalid("periods", "That time has already passed today");
			}
			previous = period;
		}
	}

	private static ApiException invalid(String field, String message) {
		return ApiException.badRequest(message, Map.of(field, message));
	}

}
