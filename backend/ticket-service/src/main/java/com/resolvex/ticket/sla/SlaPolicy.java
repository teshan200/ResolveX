package com.resolvex.ticket.sla;

/** A company's targets for one priority, as sla-service gives them. */
public record SlaPolicy(String priority, int acknowledgeMinutes, int resolveMinutes, int warnAtPercent) {

}
