package com.resolvex.tenant.closure;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonFormat;

/** What the web app receives. Times are written as "08:00". */
record ClosureView(UUID id, LocalDate date, boolean allDay, List<Period> periods, String remarks) {

	record Period(@JsonFormat(pattern = "HH:mm") LocalTime from, @JsonFormat(pattern = "HH:mm") LocalTime to) {
	}

	static ClosureView of(ClosureDate closure) {
		return new ClosureView(closure.getId(), closure.getDate(), closure.isAllDay(),
				closure.getPeriods().stream().map((period) -> new Period(period.from(), period.to())).toList(),
				closure.getRemarks());
	}

}
