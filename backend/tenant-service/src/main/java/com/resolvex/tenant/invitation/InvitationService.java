package com.resolvex.tenant.invitation;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.resolvex.tenant.common.ApiException;
import com.resolvex.tenant.identity.IdentityProviderUnavailableException;
import com.resolvex.tenant.identity.IdentityRejectedException;
import com.resolvex.tenant.identity.IdentityUserClient;
import com.resolvex.tenant.user.TenantUser;
import com.resolvex.tenant.user.TenantUserRepository;
import com.resolvex.tenant.verification.VerificationProperties;

/**
 * Lets an invited employee choose their password. The link holds a random token; only its hash is stored. Using
 * the link sets the password at Asgardeo and confirms the email (they received the link there), and a link works
 * once.
 */
@Service
public class InvitationService {

	private static final Logger log = LoggerFactory.getLogger(InvitationService.class);

	private static final String LINK_PATH = "/reset-password?token=";

	private static final String INVALID_LINK = "This invitation link is invalid or has expired.";

	private final UserInvitationRepository invitations;

	private final TenantUserRepository users;

	private final IdentityUserClient identity;

	private final InvitationSender sender;

	private final VerificationProperties properties;

	private final Duration ttl;

	private final TransactionTemplate transaction;

	private final Clock clock;

	public InvitationService(UserInvitationRepository invitations, TenantUserRepository users, IdentityUserClient identity,
			InvitationSender sender, VerificationProperties properties,
			@Value("${resolvex.invitation.ttl:7d}") Duration ttl, PlatformTransactionManager transactionManager,
			Clock clock) {
		this.invitations = invitations;
		this.users = users;
		this.identity = identity;
		this.sender = sender;
		this.properties = properties;
		this.ttl = ttl;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	/**
	 * Issues a fresh link for the user, invalidating any earlier unused one, and hands it to the sender. Never
	 * throws: the account exists either way, and the administrator can send the invitation again.
	 */
	public void issue(TenantUser user, String companyName) {
		try {
			String token = Tokens.newToken();
			Instant now = this.clock.instant();
			this.transaction.executeWithoutResult((status) -> {
				this.invitations.deleteByUserIdAndConsumedAtIsNull(user.getId());
				this.invitations.saveAndFlush(
						new UserInvitation(UUID.randomUUID(), user.getId(), Tokens.hash(token), now, now.plus(this.ttl)));
			});
			this.sender.send(user.getEmail(), user.getFullName(), companyName, linkFor(token), this.ttl);
		}
		catch (RuntimeException ex) {
			log.error("Could not issue an invitation for user {}", user.getId(), ex);
		}
	}

	/** Sets the chosen password and uses up the link. Returns the email the person now signs in with. */
	public AcceptedInvitation accept(String token, String password) {
		Instant now = this.clock.instant();
		UserInvitation invitation = this.invitations.findByTokenHash(Tokens.hash(token.trim()))
			.orElseThrow(InvitationService::invalid);
		if (invitation.isConsumed() || invitation.isExpiredAt(now)) {
			throw invalid();
		}
		TenantUser user = this.users.findById(invitation.getUserId()).orElseThrow(InvitationService::invalid);
		try {
			this.identity.setPassword(user.getAsgardeoSub(), password);
		}
		catch (IdentityRejectedException ex) {
			log.warn("Asgardeo rejected an invited employee's password: {}", ex.detail());
			throw ApiException.badRequest("Your password could not be accepted", Map.of("password",
					"This password is not accepted. Try a longer or less common one."));
		}
		catch (IdentityProviderUnavailableException ex) {
			log.error("An invitation could not be accepted because the identity provider is unavailable", ex);
			throw ApiException.serviceUnavailable("We couldn't save your password right now. Please try again in a few minutes.");
		}
		this.transaction.executeWithoutResult((status) -> {
			this.invitations.findById(invitation.getId()).ifPresent((found) -> found.markConsumed(now));
			this.users.findById(user.getId()).ifPresent((found) -> found.markEmailVerified(now));
		});
		return new AcceptedInvitation(user.getEmail());
	}

	public record AcceptedInvitation(String email) {
	}

	private String linkFor(String token) {
		String base = this.properties.frontendBaseUrl();
		return (base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + LINK_PATH + token;
	}

	private static ApiException invalid() {
		return ApiException.badRequest(INVALID_LINK, Map.of("token", INVALID_LINK));
	}

}
