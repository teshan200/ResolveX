package com.resolvex.tenant.closure;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.tenant.common.ApiException;

@Service
class ClosureService {

	/** Dates and times are those of Sri Lanka. */
	static final ZoneId ZONE = ZoneId.of("Asia/Colombo");

	private final ClosureDateRepository closures;

	private final Clock clock;

	ClosureService(ClosureDateRepository closures, Clock clock) {
		this.closures = closures;
		this.clock = clock;
	}

	/** Nearest date first. A past date is left out even before the cleanup job has removed it. */
	@Transactional(readOnly = true)
	public List<ClosureView> list(UUID tenantId) {
		return this.closures.findByTenantIdAndDateGreaterThanEqualOrderByDate(tenantId, now().toLocalDate())
			.stream()
			.map(ClosureView::of)
			.toList();
	}

	@Transactional
	public ClosureView create(UUID tenantId, ClosureDetails details) {
		ClosureRules.check(details, now(), List.of());
		if (this.closures.existsByTenantIdAndDate(tenantId, details.date())) {
			throw taken();
		}
		return save(new ClosureDate(tenantId, details, this.clock.instant()));
	}

	@Transactional
	public ClosureView update(UUID tenantId, UUID id, ClosureDetails details) {
		ClosureDate closure = find(tenantId, id);
		boolean sameDate = closure.getDate().equals(details.date());
		ClosureRules.check(details, now(), sameDate ? closure.getPeriods() : List.of());
		if (!sameDate && this.closures.existsByTenantIdAndDate(tenantId, details.date())) {
			throw taken();
		}
		closure.change(details, this.clock.instant());
		return save(closure);
	}

	@Transactional
	public void delete(UUID tenantId, UUID id) {
		this.closures.delete(find(tenantId, id));
	}

	/** The unique constraint catches two requests for the same date arriving together. */
	private ClosureView save(ClosureDate closure) {
		try {
			return ClosureView.of(this.closures.saveAndFlush(closure));
		}
		catch (DataIntegrityViolationException ex) {
			throw taken();
		}
	}

	private ClosureDate find(UUID tenantId, UUID id) {
		return this.closures.findByIdAndTenantId(id, tenantId)
			.filter((closure) -> !closure.getDate().isBefore(now().toLocalDate()))
			.orElseThrow(() -> ApiException.notFound("That exception no longer exists"));
	}

	private LocalDateTime now() {
		return LocalDateTime.ofInstant(this.clock.instant(), ZONE);
	}

	private static ApiException taken() {
		return ApiException.conflict("There is already an exception on that date. Edit it instead.", "date");
	}

}
