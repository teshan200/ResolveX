package com.resolvex.tenant.closure;

import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Closed hours within one day, in Sri Lanka time. */
@Embeddable
record ClosurePeriod(@Column(name = "starts_at", nullable = false) LocalTime from,
		@Column(name = "ends_at", nullable = false) LocalTime to) {
}
