package com.resolvex.org.identity;

import java.util.UUID;

/**
 * Who is calling, as answered by tenant-service. {@code tenantId} is null for someone who signed in but
 * has no company. {@code role} is one of SUPER_ADMIN, TENANT_ADMIN, BRANCH_MANAGER, STAFF (or null).
 * {@code enabled} is true only for an active user of an active (verified) tenant.
 */
public record Caller(String subject, String email, String name, UUID tenantId, String role, boolean enabled) {

	public boolean isSuperAdmin() {
		return this.enabled && "SUPER_ADMIN".equals(this.role);
	}

	public boolean isTenantAdmin() {
		return this.enabled && this.tenantId != null && "TENANT_ADMIN".equals(this.role);
	}

	public boolean isStaff() {
		return this.enabled && this.tenantId != null && "STAFF".equals(this.role);
	}

	public boolean isBranchManager() {
		return this.enabled && this.tenantId != null && "BRANCH_MANAGER".equals(this.role);
	}

}
