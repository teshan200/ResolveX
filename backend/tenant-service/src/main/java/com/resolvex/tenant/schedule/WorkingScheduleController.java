package com.resolvex.tenant.schedule;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.tenant.security.CurrentUser;

/** The "Working schedule" in a tenant admin's settings. Tenant admins only; see SecurityConfig. */
@RestController
@RequestMapping("/api/v1/working-schedule")
class WorkingScheduleController {

	private final WorkingScheduleService schedule;

	WorkingScheduleController(WorkingScheduleService schedule) {
		this.schedule = schedule;
	}

	@GetMapping
	List<DayView> get(@AuthenticationPrincipal CurrentUser user) {
		return this.schedule.get(user.tenantId());
	}

	@PutMapping
	List<DayView> save(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody ScheduleRequest request) {
		List<DayView> week = request.days()
			.stream()
			.map((day) -> new DayView(day.day(), day.holiday(), day.open().truncatedTo(ChronoUnit.MINUTES),
					day.close().truncatedTo(ChronoUnit.MINUTES)))
			.toList();
		return this.schedule.save(user.tenantId(), week);
	}

	record DayRequest(@NotNull DayOfWeek day, @NotNull Boolean holiday, @NotNull LocalTime open,
			@NotNull LocalTime close) {
	}

	record ScheduleRequest(@NotNull List<@NotNull @Valid DayRequest> days) {
	}

}
