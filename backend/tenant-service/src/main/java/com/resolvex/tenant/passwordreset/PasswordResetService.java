package com.resolvex.tenant.passwordreset;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.resolvex.tenant.common.ApiException;
import com.resolvex.tenant.identity.IdentityProviderUnavailableException;
import com.resolvex.tenant.identity.IdentityRejectedException;
import com.resolvex.tenant.identity.IdentityUserClient;
import com.resolvex.tenant.user.TenantUser;
import com.resolvex.tenant.user.TenantUserRepository;
import com.resolvex.tenant.user.UserStatus;
import com.resolvex.tenant.verification.VerificationProperties;

/**
 * "Forgot password". A request never reveals whether the email has an account. The link holds a random token (only
 * its hash is stored); using it sets the new password at Asgardeo.
 */
@Service
public class PasswordResetService {

	private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

	private static final Duration TTL = Duration.ofHours(1);

	private static final Duration COOLDOWN = Duration.ofSeconds(60);

	private static final String INVALID_LINK = "This password reset link is invalid or has expired.";

	private final SecureRandom random = new SecureRandom();

	private final PasswordResetTokenRepository tokens;

	private final TenantUserRepository users;

	private final IdentityUserClient identity;

	private final PasswordResetSender sender;

	private final VerificationProperties properties;

	private final TransactionTemplate transaction;

	private final Clock clock;

	public PasswordResetService(PasswordResetTokenRepository tokens, TenantUserRepository users,
			IdentityUserClient identity, PasswordResetSender sender, VerificationProperties properties,
			PlatformTransactionManager transactionManager, Clock clock) {
		this.tokens = tokens;
		this.users = users;
		this.identity = identity;
		this.sender = sender;
		this.properties = properties;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	public void request(String email) {
		this.users.findByEmailIgnoreCase(email.trim())
			.filter((user) -> user.getStatus() == UserStatus.ACTIVE)
			.ifPresent(this::issue);
	}

	private void issue(TenantUser user) {
		Instant now = this.clock.instant();
		boolean tooSoon = this.tokens.findFirstByUserIdOrderByCreatedAtDesc(user.getId())
			.map((last) -> last.getCreatedAt().plus(COOLDOWN).isAfter(now))
			.orElse(false);
		if (tooSoon) {
			return;
		}
		byte[] bytes = new byte[32];
		this.random.nextBytes(bytes);
		String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		try {
			this.transaction.executeWithoutResult((status) -> {
				this.tokens.deleteByUserId(user.getId());
				this.tokens.saveAndFlush(new PasswordResetToken(user.getId(), hash(token), now, now.plus(TTL)));
			});
			String base = this.properties.frontendBaseUrl().replaceAll("/+$", "");
			this.sender.send(user.getEmail(), user.getFullName(), base + "/reset-password?reset=" + token);
		}
		catch (RuntimeException ex) {
			// The answer must look the same whether or not the account exists, so this is only logged.
			log.error("Could not issue a password reset for user {}", user.getId(), ex);
		}
	}

	public void confirm(String token, String password) {
		Instant now = this.clock.instant();
		String tokenHash = hash(token.trim());
		PasswordResetToken reset = this.tokens.findByTokenHash(tokenHash)
			.filter((found) -> found.usableAt(now))
			.orElseThrow(PasswordResetService::invalid);
		TenantUser user = this.users.findById(reset.getUserId())
			.filter((found) -> found.getStatus() == UserStatus.ACTIVE)
			.orElseThrow(PasswordResetService::invalid);
		try {
			this.identity.setPassword(user.getAsgardeoSub(), password);
		}
		catch (IdentityRejectedException ex) {
			log.warn("Asgardeo rejected a new password: {}", ex.detail());
			throw ApiException.badRequest("Your password could not be accepted",
					Map.of("password", "This password is not accepted. Try a longer or less common one."));
		}
		catch (IdentityProviderUnavailableException ex) {
			log.error("A password could not be reset because the identity provider is unavailable", ex);
			throw ApiException
				.serviceUnavailable("We couldn't save your password right now. Please try again in a few minutes.");
		}
		this.transaction.executeWithoutResult((status) -> this.tokens.findByTokenHash(tokenHash)
			.ifPresent((found) -> found.markConsumed(now)));
	}

	private static String hash(String token) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 is not available", ex);
		}
	}

	private static ApiException invalid() {
		return ApiException.badRequest(INVALID_LINK, Map.of("token", INVALID_LINK));
	}

}
