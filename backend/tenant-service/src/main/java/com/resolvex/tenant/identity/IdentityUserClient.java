package com.resolvex.tenant.identity;

/** The part of the identity provider (Asgardeo) that registration needs. */
public interface IdentityUserClient {

	/**
	 * Creates the user and returns the provider's id for them (the token's {@code sub}).
	 *
	 * @throws IdentityUserAlreadyExistsException if the provider already has this email
	 * @throws IdentityRejectedException if the provider refused the details (for example a weak password)
	 * @throws IdentityProviderUnavailableException if the provider could not be reached or is misconfigured
	 */
	String createUser(NewIdentityUser user);

	/**
	 * Sets a new password for an existing user, used when an invited employee chooses their own.
	 *
	 * @throws IdentityRejectedException if the provider refused the password
	 * @throws IdentityProviderUnavailableException if the provider could not be reached or is misconfigured
	 */
	void setPassword(String userId, String password);

	/** Removes a user again, used to undo a half-finished registration. A missing user is not an error. */
	void deleteUser(String userId);

}
