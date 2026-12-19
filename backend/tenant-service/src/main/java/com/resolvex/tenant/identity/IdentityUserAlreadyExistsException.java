package com.resolvex.tenant.identity;

public class IdentityUserAlreadyExistsException extends RuntimeException {

	public IdentityUserAlreadyExistsException() {
		super("The identity provider already has a user with this email");
	}

}
