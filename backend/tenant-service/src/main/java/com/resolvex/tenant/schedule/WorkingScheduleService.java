package com.resolvex.tenant.schedule;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.tenant.common.ApiException;

@Service
class WorkingScheduleService {

	private static final LocalTime CLOSE = LocalTime.of(22, 0);

	private final WorkingDayRepository days;

	private final Clock clock;

	WorkingScheduleService(WorkingDayRepository days, Clock clock) {
		this.days = days;
		this.clock = clock;
	}

	/** Monday to Sunday. A company that has never saved one gets the usual hours, which are not stored. */
	@Transactional(readOnly = true)
	public List<DayView> get(UUID tenantId) {
		Map<Integer, WorkingDay> saved = saved(tenantId);
		return Arrays.stream(DayOfWeek.values()).map((day) -> {
			WorkingDay row = saved.get(day.getValue());
			return (row == null) ? usual(day)
					: new DayView(day, row.isHoliday(), row.getOpensAt(), row.getClosesAt());
		}).toList();
	}

	/**
	 * Replaces the whole week. A closing time earlier than the opening time means the branches close after midnight.
	 */
	@Transactional
	public List<DayView> save(UUID tenantId, List<DayView> week) {
		if (week.stream().map(DayView::day).distinct().count() != 7 || week.size() != 7) {
			throw invalid("days", "Send each day of the week once");
		}
		for (DayView day : week) {
			if (!day.holiday() && day.open().equals(day.close())) {
				String name = day.day().name().charAt(0) + day.day().name().substring(1).toLowerCase(java.util.Locale.ROOT);
				throw invalid("days", name + ": opening and closing times cannot be the same");
			}
		}
		Map<Integer, WorkingDay> saved = saved(tenantId);
		Instant now = this.clock.instant();
		for (DayView day : week) {
			WorkingDay row = saved.getOrDefault(day.day().getValue(), new WorkingDay(tenantId, day.day().getValue()));
			row.change(day.holiday(), day.open(), day.close(), now);
			this.days.save(row);
		}
		this.days.flush();
		return get(tenantId);
	}

	private Map<Integer, WorkingDay> saved(UUID tenantId) {
		return this.days.findByTenantId(tenantId)
			.stream()
			.collect(Collectors.toMap(WorkingDay::getDayOfWeek, Function.identity()));
	}

	private static DayView usual(DayOfWeek day) {
		boolean weekend = day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY;
		return new DayView(day, false, LocalTime.of(weekend ? 10 : 9, 0), CLOSE);
	}

	private static ApiException invalid(String field, String message) {
		return ApiException.badRequest(message, Map.of(field, message));
	}

}
