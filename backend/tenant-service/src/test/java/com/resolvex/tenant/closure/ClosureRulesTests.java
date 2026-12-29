package com.resolvex.tenant.closure;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.resolvex.tenant.common.ApiException;

/** Noon on 4 January 2027 is "now" throughout. */
class ClosureRulesTests {

	private static final LocalDate TODAY = LocalDate.of(2027, 1, 4);

	private static final LocalDateTime NOON = TODAY.atTime(12, 0);

	@Test
	void acceptsAWholeDayOrSeveralPeriods() {
		assertThatCode(() -> check(TODAY, true, List.of(), List.of())).doesNotThrowAnyException();
		assertThatCode(() -> check(TODAY.plusDays(1), false, List.of(period(16, 20), period(8, 9), period(9, 10)),
				List.of()))
			.doesNotThrowAnyException();
		assertThatCode(() -> check(TODAY, false, List.of(period(16, 20)), List.of())).doesNotThrowAnyException();
	}

	@Test
	void refusesThePast() {
		refused(TODAY.minusDays(1), true, List.of(), "date");
		refused(TODAY, false, List.of(period(8, 9)), "periods");
	}

	@Test
	void keepsAnEndedPeriodThatWasAlreadySaved() {
		assertThatCode(() -> check(TODAY, false, List.of(period(8, 9), period(16, 20)), List.of(period(8, 9))))
			.doesNotThrowAnyException();
	}

	@Test
	void refusesPeriodsThatMakeNoSense() {
		LocalDate day = TODAY.plusDays(1);
		refused(day, false, List.of(), "periods");
		refused(day, true, List.of(period(8, 9)), "periods");
		refused(day, false, List.of(period(9, 8)), "periods");
		refused(day, false, List.of(period(8, 8)), "periods");
		refused(day, false, List.of(period(10, 12), period(8, 11)), "periods");
		refused(day, false, List.of(period(1, 2), period(3, 4), period(5, 6), period(7, 8), period(9, 10),
				period(11, 12), period(13, 14)), "periods");
	}

	private static void refused(LocalDate date, boolean allDay, List<ClosurePeriod> periods, String field) {
		assertThatThrownBy(() -> check(date, allDay, periods, List.of())).isInstanceOfSatisfying(ApiException.class,
				(error) -> org.assertj.core.api.Assertions.assertThat(error.errors()).containsKey(field));
	}

	private static void check(LocalDate date, boolean allDay, List<ClosurePeriod> periods,
			List<ClosurePeriod> saved) {
		ClosureRules.check(new ClosureDetails(date, allDay, periods, ""), NOON, saved);
	}

	private static ClosurePeriod period(int from, int to) {
		return new ClosurePeriod(LocalTime.of(from, 0), LocalTime.of(to, 0));
	}

}
