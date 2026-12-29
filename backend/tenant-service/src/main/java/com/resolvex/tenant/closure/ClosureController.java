package com.resolvex.tenant.closure;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.tenant.security.CurrentUser;

/** The "Exceptions" list in a tenant admin's settings. Tenant admins only; see SecurityConfig. */
@RestController
@RequestMapping("/api/v1/closure-dates")
class ClosureController {

	private final ClosureService closures;

	ClosureController(ClosureService closures) {
		this.closures = closures;
	}

	@GetMapping
	List<ClosureView> list(@AuthenticationPrincipal CurrentUser user) {
		return this.closures.list(user.tenantId());
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	ClosureView create(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody ClosureRequest request) {
		return this.closures.create(user.tenantId(), request.details());
	}

	@PutMapping("/{id}")
	ClosureView update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
			@Valid @RequestBody ClosureRequest request) {
		return this.closures.update(user.tenantId(), id, request.details());
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
		this.closures.delete(user.tenantId(), id);
	}

	record PeriodRequest(@NotNull LocalTime from, @NotNull LocalTime to) {
	}

	record ClosureRequest(@NotNull LocalDate date, @NotNull Boolean allDay,
			List<@NotNull @Valid PeriodRequest> periods, @Size(max = 200) String remarks) {

		ClosureDetails details() {
			List<ClosurePeriod> closed = (this.periods == null) ? List.of() : this.periods.stream()
				.map((period) -> new ClosurePeriod(period.from().truncatedTo(ChronoUnit.MINUTES),
						period.to().truncatedTo(ChronoUnit.MINUTES)))
				.toList();
			return new ClosureDetails(this.date, this.allDay, closed,
					(this.remarks == null) ? "" : this.remarks.strip());
		}

	}

}
