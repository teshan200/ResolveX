package com.resolvex.tenant.identity;

public class IdentityRejectedException extends RuntimeException {

	private final String detail;

	public IdentityRejectedException(String detail) {
		super("The identity provider rejected the details: " + detail);
		this.detail = detail;
	}

	/** The provider's own explanation. For our logs and for detecting a password problem, not for users. */
	public String detail() {
		return this.detail;
	}

}
