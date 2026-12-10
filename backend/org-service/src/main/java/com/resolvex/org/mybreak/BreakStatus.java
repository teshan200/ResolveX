package com.resolvex.org.mybreak;

/** Where a break request stands. PENDING and APPROVED are "open": no new request can be made meanwhile. */
public enum BreakStatus {

	PENDING, APPROVED, REJECTED, ENDED

}
