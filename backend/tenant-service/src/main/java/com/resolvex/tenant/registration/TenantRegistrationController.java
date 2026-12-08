package com.resolvex.tenant.registration;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/** Public endpoint: a new restaurant chain has no account yet, so no token is required. */
@RestController
@RequestMapping("/api/v1/tenants")
class TenantRegistrationController {

	private final RegistrationService registration;

	TenantRegistrationController(RegistrationService registration) {
		this.registration = registration;
	}

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	RegisterTenantResponse register(@Valid @RequestBody RegisterTenantRequest request) {
		return this.registration.register(request);
	}

}
