package com.resolvex.org.mybreak;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.resolvex.org.common.ApiException;
import com.resolvex.org.identity.Caller;

/** A staff member's own break. Who they are always comes from the sign-in, never from the request. */
@Service
class MyBreakService {

	private static final String ALREADY_OPEN = "You already have a break request.";

	private final StaffLookup staff;

	private final BreakRequestRepository breaks;

	private final Clock clock;

	MyBreakService(StaffLookup staff, BreakRequestRepository breaks, Clock clock) {
		this.staff = staff;
		this.breaks = breaks;
		this.clock = clock;
	}

	MyBreak current(Caller caller) {
		return this.breaks.findFirstByTenantIdAndEmployeeIdOrderByRequestedAtDesc(caller.tenantId(), employeeId(caller))
			.map(MyBreak::of)
			.orElse(MyBreak.NONE);
	}

	MyBreak request(Caller caller) {
		UUID employeeId = employeeId(caller);
		boolean open = this.breaks.findFirstByTenantIdAndEmployeeIdOrderByRequestedAtDesc(caller.tenantId(), employeeId)
			.map((last) -> last.getStatus() == BreakStatus.PENDING || last.getStatus() == BreakStatus.APPROVED)
			.orElse(false);
		if (open) {
			throw ApiException.conflict(ALREADY_OPEN, "break");
		}
		try {
			return MyBreak.of(this.breaks.saveAndFlush(
					new BreakRequest(UUID.randomUUID(), caller.tenantId(), employeeId, this.clock.instant())));
		}
		catch (DataIntegrityViolationException ex) {
			// Two requests at once: the database lets only one of them through.
			throw ApiException.conflict(ALREADY_OPEN, "break");
		}
	}

	private UUID employeeId(Caller caller) {
		return this.staff
			.findFirstByTenantIdAndEmailIgnoreCaseAndBranchManagerFalseAndRemovedAtIsNull(caller.tenantId(),
					caller.email())
			.orElseThrow(() -> ApiException.notFound("We couldn't find your employee record."))
			.getId();
	}

	/** {@code status} is NONE for someone who has never asked for a break. */
	record MyBreak(String status, Instant requestedAt, Instant returnAt) {

		static final MyBreak NONE = new MyBreak("NONE", null, null);

		static MyBreak of(BreakRequest request) {
			return new MyBreak(request.getStatus().name(), request.getRequestedAt(), request.getReturnAt());
		}

	}

}
