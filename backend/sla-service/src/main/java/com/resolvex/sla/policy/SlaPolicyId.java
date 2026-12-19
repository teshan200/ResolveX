package com.resolvex.sla.policy;

import java.io.Serializable;
import java.util.UUID;

/** Key of {@link SlaPolicy}: one row per company and priority. */
public record SlaPolicyId(UUID tenantId, Priority priority) implements Serializable {

}
