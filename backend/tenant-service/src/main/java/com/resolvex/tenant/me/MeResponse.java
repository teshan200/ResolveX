package com.resolvex.tenant.me;

import java.util.UUID;

import com.resolvex.tenant.tenant.TenantStatus;
import com.resolvex.tenant.user.UserRole;

/**
 * Who the caller is. {@code registered} is false for someone who has signed in but has no tenant
 * yet; {@code enabled} is true only for an active user of an active tenant.
 */
public record MeResponse(String subject, String email, String name, boolean registered, boolean enabled,
		UserRole role, TenantInfo tenant) {

	public record TenantInfo(UUID id, String name, TenantStatus status) {
	}

}
