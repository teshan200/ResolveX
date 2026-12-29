package com.resolvex.tenant.passwordreset;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Public: whoever forgot their password cannot be signed in. */
@RestController
@RequestMapping("/api/v1/password-resets")
class PasswordResetController {

	private final PasswordResetService resets;

	PasswordResetController(PasswordResetService resets) {
		this.resets = resets;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.ACCEPTED)
	void request(@Valid @RequestBody ResetRequest request) {
		this.resets.request(request.email());
	}

	@PostMapping("/confirm")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void confirm(@Valid @RequestBody ConfirmRequest request) {
		this.resets.confirm(request.token(), request.password());
	}

	record ResetRequest(@NotBlank(message = "Enter your email") @Email(message = "Enter a valid email") String email) {
	}

	record ConfirmRequest(@NotBlank(message = "The reset link is incomplete") String token,
			@NotBlank(message = "Enter a password") @Size(max = 128, message = "The password is too long") String password) {

		@Override
		public String toString() {
			return "ConfirmRequest[token=<hidden>, password=<hidden>]";
		}

	}

}
