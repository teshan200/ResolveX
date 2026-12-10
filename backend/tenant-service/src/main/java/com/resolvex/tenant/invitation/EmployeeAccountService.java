package com.resolvex.tenant.invitation;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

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
import com.resolvex.tenant.security.CurrentUser;
import com.resolvex.tenant.user.TenantUser;
import com.resolvex.tenant.user.TenantUserRepository;
import com.resolvex.tenant.user.UserRole;

/**
 * Sign-in accounts for the employees a tenant administrator adds. The account is created at Asgardeo with a random
 * placeholder password that nobody sees, and the employee gets an invitation link to choose their own. The tenant is
 * always the administrator's own, taken from their verified token and never from the request.
 */
@Service
public class EmployeeAccountService {

	private static final Logger log = LoggerFactory.getLogger(EmployeeAccountService.class);

	private static final String EMAIL_TAKEN = "A ResolveX account with this email already exists.";

	private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

	private final IdentityUserClient identity;

	private final TenantUserRepository users;

	private final UserInvitationRepository invitationRows;

	private final InvitationService invitations;

	private final TransactionTemplate transaction;

	private final Clock clock;

	public EmployeeAccountService(IdentityUserClient identity, TenantUserRepository users,
			UserInvitationRepository invitationRows, InvitationService invitations,
			PlatformTransactionManager transactionManager, Clock clock) {
		this.identity = identity;
		this.users = users;
		this.invitationRows = invitationRows;
		this.invitations = invitations;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	/**
	 * Makes sure the employee has an account with these details. A new account is invited; an existing one is
	 * updated. A changed email is a new sign-in, so it is invited again. Returns whether an invitation was issued.
	 * A branch manager may only create a new STAFF account.
	 */
	public boolean save(CurrentUser admin, UUID employeeId, String rawEmail, String rawName, String rawRole) {
		Map<String, String> errors = new LinkedHashMap<>();
		String email = (rawEmail == null) ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);
		String name = (rawName == null) ? "" : rawName.trim().replaceAll("\\s+", " ");
		if (!EMAIL.matcher(email).matches() || email.length() > 255) {
			errors.put("email", "Enter a valid work email");
		}
		if (name.isEmpty() || name.length() > 200) {
			errors.put("name", "Enter the full name");
		}
		UserRole role = employeeRole(rawRole);
		if (role == null) {
			errors.put("role", "The role must be BRANCH_MANAGER or STAFF");
		}
		if (!errors.isEmpty()) {
			throw ApiException.badRequest("Validation failed", errors);
		}

		boolean byBranchManager = admin.role() == UserRole.BRANCH_MANAGER;
		if (byBranchManager && role != UserRole.STAFF) {
			throw ApiException.forbidden("A branch manager can only add staff");
		}

		Optional<TenantUser> existing = this.users.findByEmployeeId(employeeId);
		if (existing.isEmpty()) {
			return create(admin, employeeId, email, name, role);
		}
		TenantUser user = existing.get();
		if (!user.getTenantId().equals(admin.tenantId())) {
			// Another company's employee answers like one that does not exist.
			throw ApiException.notFound("Employee account not found");
		}
		if (byBranchManager) {
			// This service does not know which branch an account belongs to, so a branch manager never changes one.
			throw ApiException.forbidden("Only a tenant administrator can change an existing account");
		}
		if (user.getEmail().equalsIgnoreCase(email)) {
			user.changeName(name);
			user.changeRole(role);
			this.users.saveAndFlush(user);
			return false;
		}
		return changeEmail(admin, user, email, name, role);
	}

	/** Deletes the account (at Asgardeo and here). An employee without an account is not an error. */
	public void remove(CurrentUser admin, UUID employeeId) {
		Optional<TenantUser> existing = this.users.findByEmployeeId(employeeId)
			.filter((user) -> user.getTenantId().equals(admin.tenantId()));
		if (existing.isEmpty()) {
			return;
		}
		TenantUser user = existing.get();
		try {
			this.identity.deleteUser(user.getAsgardeoSub());
		}
		catch (IdentityProviderUnavailableException ex) {
			log.error("Could not delete the account of employee {} because the identity provider is unavailable",
					employeeId, ex);
			throw ApiException.serviceUnavailable("We couldn't remove the sign-in account right now. Please try again.");
		}
		this.users.delete(user);
		this.users.flush();
	}

	/** Issues a new link for an employee who has not chosen a password yet, for example because the first one expired. */
	public void resendInvitation(CurrentUser admin, UUID employeeId) {
		TenantUser user = this.users.findByEmployeeId(employeeId)
			.filter((found) -> found.getTenantId().equals(admin.tenantId()))
			.orElseThrow(() -> ApiException.notFound("Employee account not found"));
		if (user.getEmailVerifiedAt() != null) {
			throw ApiException.conflict("This person has already chosen a password.", "invitation");
		}
		this.invitations.issue(user, admin.tenantName());
	}

	private boolean create(CurrentUser admin, UUID employeeId, String email, String name, UserRole role) {
		if (this.users.existsByEmailIgnoreCase(email)) {
			throw ApiException.conflict(EMAIL_TAKEN, "email");
		}
		String sub = createIdentityUser(email, name, admin.tenantId());
		TenantUser user = TenantUser.forEmployee(UUID.randomUUID(), sub, admin.tenantId(), employeeId, email, name, role,
				this.clock.instant());
		try {
			this.users.saveAndFlush(user);
		}
		catch (DataIntegrityViolationException ex) {
			undoIdentityUser(sub);
			throw ApiException.conflict(EMAIL_TAKEN, "email");
		}
		catch (RuntimeException ex) {
			undoIdentityUser(sub);
			throw ex;
		}
		this.invitations.issue(user, admin.tenantName());
		return true;
	}

	private boolean changeEmail(CurrentUser admin, TenantUser user, String email, String name, UserRole role) {
		if (this.users.existsByEmailIgnoreCase(email)) {
			throw ApiException.conflict(EMAIL_TAKEN, "email");
		}
		String oldSub = user.getAsgardeoSub();
		String newSub = createIdentityUser(email, name, admin.tenantId());
		try {
			this.transaction.executeWithoutResult((status) -> {
				TenantUser fresh = this.users.findById(user.getId()).orElseThrow();
				fresh.changeIdentity(newSub, email);
				fresh.changeName(name);
				fresh.changeRole(role);
				this.users.saveAndFlush(fresh);
				this.invitationRows.deleteByUserIdAndConsumedAtIsNull(fresh.getId());
			});
		}
		catch (DataIntegrityViolationException ex) {
			undoIdentityUser(newSub);
			throw ApiException.conflict(EMAIL_TAKEN, "email");
		}
		catch (RuntimeException ex) {
			undoIdentityUser(newSub);
			throw ex;
		}
		undoIdentityUser(oldSub);
		this.invitations.issue(this.users.findById(user.getId()).orElseThrow(), admin.tenantName());
		return true;
	}

	private String createIdentityUser(String email, String name, UUID tenantId) {
		int space = name.indexOf(' ');
		String givenName = (space < 0) ? name : name.substring(0, space);
		String familyName = (space < 0) ? null : name.substring(space + 1);
		try {
			return this.identity.createUser(
					new NewIdentityUser(email, Tokens.placeholderPassword(), givenName, familyName, null, tenantId));
		}
		catch (IdentityUserAlreadyExistsException ex) {
			throw ApiException.conflict(EMAIL_TAKEN, "email");
		}
		catch (IdentityRejectedException ex) {
			log.warn("Asgardeo rejected an employee account: {}", ex.detail());
			throw ApiException.badRequest("The account could not be created", Map.of("email", "This email is not accepted."));
		}
		catch (IdentityProviderUnavailableException ex) {
			log.error("An employee account could not be created because the identity provider is unavailable", ex);
			throw ApiException.serviceUnavailable("We couldn't create the sign-in account right now. Please try again.");
		}
	}

	private void undoIdentityUser(String sub) {
		try {
			this.identity.deleteUser(sub);
		}
		catch (RuntimeException ex) {
			log.error("Could not remove Asgardeo user {}; remove it by hand", sub, ex);
		}
	}

	private static UserRole employeeRole(String role) {
		if ("BRANCH_MANAGER".equals(role)) {
			return UserRole.BRANCH_MANAGER;
		}
		return "STAFF".equals(role) ? UserRole.STAFF : null;
	}

}
