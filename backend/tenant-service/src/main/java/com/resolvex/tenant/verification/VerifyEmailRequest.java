package com.resolvex.tenant.verification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VerifyEmailRequest(

		@NotBlank(message = "The verification link is incomplete")
		@Size(max = 200, message = "The verification link is invalid")
		String token) {

}
