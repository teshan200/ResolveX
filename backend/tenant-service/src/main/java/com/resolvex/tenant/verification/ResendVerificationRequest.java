package com.resolvex.tenant.verification;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResendVerificationRequest(

		@NotBlank(message = "Enter your work email")
		@Email(regexp = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", message = "Enter a valid email")
		@Size(max = 255, message = "Email is too long")
		String email) {

}
