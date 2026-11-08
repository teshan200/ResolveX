package com.resolvex.tenant.registration;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * What the registration form sends. The rules are enforced here on the server whatever the front end
 * checks; the messages are the ones shown next to the fields.
 */
public record RegisterTenantRequest(

		@NotBlank(message = "Enter your company name")
		@Size(min = 2, max = 200, message = "Enter your company name (2 to 200 characters)")
		String companyName,

		@NotBlank(message = "Enter your full name")
		@Size(min = 2, max = 200, message = "Enter your full name (2 to 200 characters)")
		String adminName,

		@NotBlank(message = "Enter a phone number")
		@Pattern(regexp = "^\\+?[0-9 ]{9,15}$", message = "Enter a valid phone number, e.g. +94 77 123 4567")
		String phone,

		@NotBlank(message = "Enter your work email")
		@Email(regexp = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", message = "Enter a valid email")
		@Size(max = 255, message = "Email is too long")
		String email,

		@NotBlank(message = "Enter a password")
		@Size(min = 8, max = 128, message = "Use between 8 and 128 characters")
		@Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*[0-9]).*$",
				message = "Use a lowercase letter, an uppercase letter and a number")
		String password,

		@NotNull(message = "You must accept the Terms of Service and Privacy Policy")
		@AssertTrue(message = "You must accept the Terms of Service and Privacy Policy")
		Boolean acceptTerms) {

	/** Keeps the password out of logs if this object is ever printed. */
	@Override
	public String toString() {
		return "RegisterTenantRequest[companyName=" + this.companyName + ", email=" + this.email
				+ ", password=<hidden>]";
	}

}
