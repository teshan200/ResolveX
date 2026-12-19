package com.resolvex.tenant.verification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.tenant.tenant.Tenant;
import com.resolvex.tenant.tenant.TenantRepository;
import com.resolvex.tenant.tenant.TenantStatus;
import com.resolvex.tenant.user.TenantUser;
import com.resolvex.tenant.user.TenantUserRepository;
import com.resolvex.tenant.user.UserRole;
import com.resolvex.tenant.user.UserStatus;

@SpringBootTest
@Transactional
class EmailVerificationRepositoryTests {

	@Autowired
	private TenantRepository tenants;

	@Autowired
	private TenantUserRepository users;

	@Autowired
	private EmailVerificationRepository verifications;

	@Test
	void findsALinkByItsHashAndTheLatestLinkOfAUser() {
		TenantUser user = savedUser();
		Instant now = Instant.now();
		this.verifications.saveAndFlush(
				new EmailVerification(UUID.randomUUID(), user.getId(), hash('a'), now.minusSeconds(120), now.plus(1, ChronoUnit.DAYS)));
		this.verifications.saveAndFlush(
				new EmailVerification(UUID.randomUUID(), user.getId(), hash('b'), now, now.plus(1, ChronoUnit.DAYS)));

		assertThat(this.verifications.findByTokenHash(hash('a'))).isPresent();
		assertThat(this.verifications.findByTokenHash(hash('z'))).isEmpty();
		assertThat(this.verifications.findFirstByUserIdOrderByCreatedAtDesc(user.getId()))
			.hasValueSatisfying((latest) -> assertThat(latest.getTokenHash()).isEqualTo(hash('b')));
	}

	@Test
	void deletingUnusedLinksKeepsTheOnesThatWereUsed() {
		TenantUser user = savedUser();
		Instant now = Instant.now();
		EmailVerification used = new EmailVerification(UUID.randomUUID(), user.getId(), hash('a'), now, now.plus(1, ChronoUnit.DAYS));
		used.markConsumed(now);
		this.verifications.saveAndFlush(used);
		this.verifications.saveAndFlush(
				new EmailVerification(UUID.randomUUID(), user.getId(), hash('b'), now, now.plus(1, ChronoUnit.DAYS)));

		this.verifications.deleteByUserIdAndConsumedAtIsNull(user.getId());
		this.verifications.flush();

		assertThat(this.verifications.findByTokenHash(hash('a'))).isPresent();
		assertThat(this.verifications.findByTokenHash(hash('b'))).isEmpty();
	}

	@Test
	void expiryAndConsumptionAreReadFromTheRow() {
		Instant now = Instant.now();
		EmailVerification link = new EmailVerification(UUID.randomUUID(), UUID.randomUUID(), hash('a'), now,
				now.plusSeconds(60));

		assertThat(link.isExpiredAt(now.plusSeconds(59))).isFalse();
		assertThat(link.isExpiredAt(now.plusSeconds(60))).isTrue();
		assertThat(link.isConsumed()).isFalse();
		link.markConsumed(now);
		assertThat(link.isConsumed()).isTrue();
	}

	@Test
	void markingTheEmailVerifiedKeepsTheFirstTimeAndActivationSkipsSuspendedTenants() {
		Instant first = Instant.parse("2026-11-08T10:00:00Z");
		TenantUser user = savedUser();
		user.markEmailVerified(first);
		user.markEmailVerified(first.plusSeconds(500));
		assertThat(user.getEmailVerifiedAt()).isEqualTo(first);

		Tenant pending = new Tenant(UUID.randomUUID(), "A", TenantStatus.PENDING, first);
		pending.activateIfPending();
		assertThat(pending.getStatus()).isEqualTo(TenantStatus.ACTIVE);
		Tenant suspended = new Tenant(UUID.randomUUID(), "B", TenantStatus.SUSPENDED, first);
		suspended.activateIfPending();
		assertThat(suspended.getStatus()).isEqualTo(TenantStatus.SUSPENDED);
	}

	private TenantUser savedUser() {
		Tenant tenant = this.tenants.saveAndFlush(
				new Tenant(UUID.randomUUID(), "Spice Garden", TenantStatus.PENDING, Instant.now()));
		return this.users.saveAndFlush(new TenantUser(UUID.randomUUID(), "sub-" + UUID.randomUUID(), tenant.getId(),
				UUID.randomUUID() + "@example.com", "Marcus Vance", UserRole.TENANT_ADMIN, UserStatus.ACTIVE,
				Instant.now()));
	}

	private static String hash(char c) {
		return String.valueOf(c).repeat(64);
	}

}
