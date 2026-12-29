package com.resolvex.tenant.schedule;

import java.io.Serializable;
import java.util.UUID;

/** A company has one row per weekday. */
record WorkingDayId(UUID tenantId, int dayOfWeek) implements Serializable {
}
