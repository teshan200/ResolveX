package com.resolvex.tenant.me;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.tenant.security.CurrentUser;

@RestController
@RequestMapping("/api/v1/me")
class MeController {

	@GetMapping
	MeResponse me(@AuthenticationPrincipal CurrentUser user) {
		MeResponse.TenantInfo tenant = user.registered()
				? new MeResponse.TenantInfo(user.tenantId(), user.tenantName(), user.tenantStatus())
				: null;
		return new MeResponse(user.subject(), user.email(), user.name(), user.registered(), user.enabled(),
				user.role(), tenant);
	}

}
