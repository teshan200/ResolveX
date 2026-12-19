package com.resolvex.tenant.security;

import java.util.UUID;

import com.resolvex.tenant.tenant.TenantStatus;
import com.resolvex.tenant.user.UserRole;
import com.resolvex.tenant.user.UserStatus;

/**
 * Who is calling, as known to us. The tenant and role come from our own database, looked up by the
 * token's subject, never from the request or from claims the user could change.
 *
 * <p>A person who has signed in with Asgardeo but has no record yet (for example a new Google user)
 * is not registered: the tenant, role and statuses are {@code null}.
 */
public record CurrentUser(String subject, String email, String name, UUID tenantId, String tenantName,
		TenantStatus tenantStatus, UserRole role, UserStatus userStatus) {

	public boolean registered() {
		return this.tenantId != null;
	}

	/** True only for an active user of an active tenant. */
	public boolean enabled() {
		return registered() && this.userStatus == UserStatus.ACTIVE && this.tenantStatus == TenantStatus.ACTIVE;
	}

	public static CurrentUser unregistered(String subject, String email, String name) {
		return new CurrentUser(subject, email, name, null, null, null, null, null);
	}

}
