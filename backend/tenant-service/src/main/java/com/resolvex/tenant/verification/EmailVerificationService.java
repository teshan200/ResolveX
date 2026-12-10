package com.resolvex.tenant.verification;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.resolvex.tenant.common.ApiException;
import com.resolvex.tenant.tenant.Tenant;
import com.resolvex.tenant.tenant.TenantRepository;
import com.resolvex.tenant.tenant.TenantStatus;
import com.resolvex.tenant.user.TenantUser;
import com.resolvex.tenant.user.TenantUserRepository;

/**
 * Confirms that a new administrator owns the email address they registered with. The email holds a
 * link with a random token (256 bits, so it cannot be guessed); only the token's hash is stored.
 * Using the link marks the email verified and activates a tenant that was waiting (PENDING).
 */
@Service
public class EmailVerificationService {

	private static final Logger log = LoggerFactory.getLogger(EmailVerificationService.class);

	private static final String LINK_PATH = "/verify-email/confirm?token=";

	private static final String INVALID_LINK = "This verification link is invalid or has expired.";

	private final EmailVerificationRepository verifications;

	private final TenantUserRepository users;

	private final TenantRepository tenants;

	private final VerificationEmailSender sender;

	private final VerificationProperties properties;

	private final TransactionTemplate transaction;

	private final Clock clock;

	private final SecureRandom random = new SecureRandom();

	public EmailVerificationService(EmailVerificationRepository verifications, TenantUserRepository users,
			TenantRepository tenants, VerificationEmailSender sender, VerificationProperties properties,
			PlatformTransactionManager transactionManager, Clock clock) {
		this.verifications = verifications;
		this.users = users;
		this.tenants = tenants;
		this.sender = sender;
		this.properties = properties;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	/**
	 * Creates a fresh link for the user, invalidating any earlier unused one, and emails it. Never
	 * throws: if the email cannot be sent, registration is still complete and the user can ask for
	 * another link.
	 */
	public void sendLink(TenantUser user) {
		try {
			String token = newToken();
			Instant now = this.clock.instant();
			this.transaction.executeWithoutResult((status) -> {
				this.verifications.deleteByUserIdAndConsumedAtIsNull(user.getId());
				this.verifications.saveAndFlush(new EmailVerification(UUID.randomUUID(), user.getId(), hash(token), now,
						now.plus(this.properties.tokenTtl())));
			});
			this.sender.send(user.getEmail(), firstName(user.getFullName()), linkFor(token),
					this.properties.tokenTtl());
		}
		catch (RuntimeException ex) {
			log.error("Could not send the verification email to user {}", user.getId(), ex);
		}
	}

	/**
	 * Sends a new link if the email belongs to a tenant that is still waiting, and the last email was
	 * sent long enough ago. Says nothing either way, so it cannot be used to find out who is registered.
	 */
	public void resend(String email) {
		Optional<TenantUser> user = this.users.findByEmailIgnoreCase(email.trim());
		if (user.isEmpty()) {
			return;
		}
		Optional<Tenant> tenant = this.tenants.findById(user.get().getTenantId());
		if (tenant.isEmpty() || tenant.get().getStatus() != TenantStatus.PENDING) {
			return;
		}
		Instant now = this.clock.instant();
		Optional<EmailVerification> latest = this.verifications
			.findFirstByUserIdOrderByCreatedAtDesc(user.get().getId());
		if (latest.isPresent() && !latest.get().isConsumed()
				&& now.isBefore(latest.get().getCreatedAt().plus(this.properties.resendCooldown()))) {
			return;
		}
		sendLink(user.get());
	}

	public VerifyEmailResponse verify(String token) {
		String tokenHash = hash(token.trim());
		Instant now = this.clock.instant();
		return this.transaction.execute((status) -> {
			EmailVerification link = this.verifications.findByTokenHash(tokenHash).orElseThrow(() -> invalid());
			if (!link.isConsumed() && link.isExpiredAt(now)) {
				throw invalid();
			}
			TenantUser user = this.users.findById(link.getUserId()).orElseThrow(() -> invalid());
			Tenant tenant = this.tenants.findById(user.getTenantId()).orElseThrow(() -> invalid());
			// Using the same link again is harmless: it changes nothing and gives the same answer.
			if (!link.isConsumed()) {
				link.markConsumed(now);
				user.markEmailVerified(now);
				tenant.activateIfPending();
			}
			return new VerifyEmailResponse(tenant.getId(), user.getEmail(), tenant.getStatus());
		});
	}

	private String linkFor(String token) {
		String base = this.properties.frontendBaseUrl();
		return (base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + LINK_PATH + token;
	}

	private String newToken() {
		byte[] bytes = new byte[32];
		this.random.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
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

	private static String firstName(String fullName) {
		int space = fullName.indexOf(' ');
		return (space < 0) ? fullName : fullName.substring(0, space);
	}

	private static ApiException invalid() {
		return ApiException.badRequest(INVALID_LINK, Map.of("token", INVALID_LINK));
	}

}
