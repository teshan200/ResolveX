package com.resolvex.tenant.verification;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/** Public endpoints: the person clicking the link in their email is not signed in yet. */
@RestController
@RequestMapping("/api/v1/tenants")
class EmailVerificationController {

	private final EmailVerificationService verification;

	EmailVerificationController(EmailVerificationService verification) {
		this.verification = verification;
	}

	@PostMapping("/verify-email")
	VerifyEmailResponse verify(@Valid @RequestBody VerifyEmailRequest request) {
		return this.verification.verify(request.token());
	}

	/** Always answers 202, whether or not an email was sent. */
	@PostMapping("/resend-verification")
	@ResponseStatus(HttpStatus.ACCEPTED)
	void resend(@Valid @RequestBody ResendVerificationRequest request) {
		this.verification.resend(request.email());
	}

}
