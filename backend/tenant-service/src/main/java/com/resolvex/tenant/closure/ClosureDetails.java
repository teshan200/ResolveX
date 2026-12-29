package com.resolvex.tenant.closure;

import java.time.LocalDate;
import java.util.List;

/** What a tenant admin enters for one date. A date closed all day has no periods. */
record ClosureDetails(LocalDate date, boolean allDay, List<ClosurePeriod> periods, String remarks) {
}
