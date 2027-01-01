package com.resolvex.ticket.identity;

import java.util.UUID;

/**
 * Who is calling, as answered by tenant-service. {@code tenantId} is null for someone who signed in but
 * has no company. {@code role} is one of SUPER_ADMIN, TENANT_ADMIN, BRANCH_MANAGER, STAFF (or null).
 * {@code enabled} is true only for an active user of an active (verified) tenant.
 */
public record Caller(String subject, String email, String name, UUID tenantId, String role, boolean enabled) {

	/** An active member of an active company. Only they have any role here. */
	public boolean isActiveMember() {
		return this.enabled && this.tenantId != null && this.role != null;
	}

}
