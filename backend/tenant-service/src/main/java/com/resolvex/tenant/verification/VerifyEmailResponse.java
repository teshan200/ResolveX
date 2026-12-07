package com.resolvex.tenant.verification;

import java.util.UUID;

import com.resolvex.tenant.tenant.TenantStatus;

public record VerifyEmailResponse(UUID tenantId, String email, TenantStatus status) {

}
