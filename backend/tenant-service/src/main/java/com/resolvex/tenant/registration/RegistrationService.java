package com.resolvex.tenant.registration;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.resolvex.tenant.common.ApiException;
import com.resolvex.tenant.identity.IdentityProviderUnavailableException;
import com.resolvex.tenant.identity.IdentityRejectedException;
import com.resolvex.tenant.identity.IdentityUserAlreadyExistsException;
import com.resolvex.tenant.identity.IdentityUserClient;
import com.resolvex.tenant.identity.NewIdentityUser;
import com.resolvex.tenant.tenant.Tenant;
import com.resolvex.tenant.tenant.TenantRepository;
import com.resolvex.tenant.tenant.TenantStatus;
import com.resolvex.tenant.user.TenantUser;
import com.resolvex.tenant.user.TenantUserRepository;
import com.resolvex.tenant.user.UserRole;
import com.resolvex.tenant.user.UserStatus;
import com.resolvex.tenant.verification.EmailVerificationService;

/**
 * Registers a restaurant chain. The user is created in Asgardeo first; then the tenant and its
 * administrator are saved together in one database transaction. If the database step fails, the
 * Asgardeo user is deleted again so no half-finished registration is left behind. The new tenant
 * stays PENDING until it is activated (after email verification, in a later step).
 */
@Service
public class RegistrationService {

	private static final Logger log = LoggerFactory.getLogger(RegistrationService.class);

	private static final String EMAIL_TAKEN = "An account with this email already exists.";

	private final IdentityUserClient identity;

	private final TenantRepository tenants;

	private final TenantUserRepository users;

	private final EmailVerificationService emailVerification;

	private final TransactionTemplate transaction;

	private final Clock clock;

	public RegistrationService(IdentityUserClient identity, TenantRepository tenants, TenantUserRepository users,
			EmailVerificationService emailVerification, PlatformTransactionManager transactionManager, Clock clock) {
		this.identity = identity;
		this.tenants = tenants;
		this.users = users;
		this.emailVerification = emailVerification;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	public RegisterTenantResponse register(RegisterTenantRequest request) {
		String email = request.email().trim().toLowerCase(Locale.ROOT);
		String companyName = squash(request.companyName());
		String adminName = squash(request.adminName());
		String phone = request.phone().replace(" ", "");

		if (this.users.existsByEmailIgnoreCase(email)) {
			throw ApiException.conflict(EMAIL_TAKEN, "email");
		}

		UUID tenantId = UUID.randomUUID();
		String identityUserId = createIdentityUser(email, request.password(), adminName, phone, tenantId);

		Instant now = this.clock.instant();
		TenantUser admin = new TenantUser(UUID.randomUUID(), identityUserId, tenantId, email, adminName, phone,
				UserRole.TENANT_ADMIN, UserStatus.ACTIVE, now);
		try {
			this.transaction.executeWithoutResult((status) -> {
				this.tenants.saveAndFlush(new Tenant(tenantId, companyName, TenantStatus.PENDING, now, now));
				this.users.saveAndFlush(admin);
			});
		}
		catch (DataIntegrityViolationException ex) {
			// Most likely two registrations with the same email at the same moment.
			undoIdentityUser(identityUserId);
			throw ApiException.conflict(EMAIL_TAKEN, "email");
		}
		catch (RuntimeException ex) {
			undoIdentityUser(identityUserId);
			throw ex;
		}
		// The account exists now; a failure to send the email must not undo it (the user can resend).
		this.emailVerification.sendLink(admin);
		return new RegisterTenantResponse(tenantId, email);
	}

	private String createIdentityUser(String email, String password, String adminName, String phone, UUID tenantId) {
		int space = adminName.indexOf(' ');
		String givenName = (space < 0) ? adminName : adminName.substring(0, space);
		String familyName = (space < 0) ? null : adminName.substring(space + 1);
		try {
			return this.identity.createUser(new NewIdentityUser(email, password, givenName, familyName, phone, tenantId));
		}
		catch (IdentityUserAlreadyExistsException ex) {
			throw ApiException.conflict(EMAIL_TAKEN, "email");
		}
		catch (IdentityRejectedException ex) {
			log.warn("Asgardeo rejected a registration: {}", ex.detail());
			Map<String, String> errors = ex.detail().toLowerCase(Locale.ROOT).contains("password")
					? Map.of("password", "This password is not accepted. Try a longer or less common one.")
					: Map.of();
			throw ApiException.badRequest("Your details could not be accepted", errors);
		}
		catch (IdentityProviderUnavailableException ex) {
			log.error("Registration failed because the identity provider is unavailable", ex);
			throw ApiException
				.serviceUnavailable("We couldn't create your account right now. Please try again in a few minutes.");
		}
	}

	private void undoIdentityUser(String identityUserId) {
		try {
			this.identity.deleteUser(identityUserId);
		}
		catch (RuntimeException ex) {
			log.error("Could not remove Asgardeo user {} after a failed registration; remove it by hand",
					identityUserId, ex);
		}
	}

	/** Trims and collapses runs of whitespace. */
	private static String squash(String value) {
		return value.trim().replaceAll("\\s+", " ");
	}

}
