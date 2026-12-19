package com.resolvex.tenant.registration;

import java.util.UUID;

public record RegisterTenantResponse(UUID tenantId, String email) {

}
