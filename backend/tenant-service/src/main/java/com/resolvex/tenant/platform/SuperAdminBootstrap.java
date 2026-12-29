package com.resolvex.tenant.platform;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.resolvex.tenant.identity.IdentityProviderUnavailableException;
import com.resolvex.tenant.identity.IdentityRejectedException;
import com.resolvex.tenant.identity.IdentityUserAlreadyExistsException;
import com.resolvex.tenant.identity.IdentityUserClient;
import com.resolvex.tenant.identity.NewIdentityUser;
import com.resolvex.tenant.tenant.Tenant;
import com.resolvex.tenant.tenant.TenantRepository;
import com.resolvex.tenant.user.TenantUser;
import com.resolvex.tenant.user.TenantUserRepository;
import com.resolvex.tenant.user.UserRole;
import com.resolvex.tenant.user.UserStatus;

/**
 * Creates the first super admin when the service starts and the settings ask for one. There is deliberately no
 * public way to become a super admin: this runs only from settings on the machine hosting the service, and
 * does nothing once any super admin exists.
 */
@Component
@EnableConfigurationProperties(SuperAdminProperties.class)
public class SuperAdminBootstrap implements ApplicationRunner {

	public enum Outcome {

		NOT_CONFIGURED, ALREADY_EXISTS, CREATED, REFUSED

	}

	private static final Logger log = LoggerFactory.getLogger(SuperAdminBootstrap.class);

	private static final String PLATFORM_NAME = "ResolveX Platform";

	private final SuperAdminProperties settings;

	private final IdentityUserClient identity;

	private final TenantRepository tenants;

	private final TenantUserRepository users;

	private final TransactionTemplate transaction;

	private final Clock clock;

	public SuperAdminBootstrap(SuperAdminProperties settings, IdentityUserClient identity, TenantRepository tenants,
			TenantUserRepository users, PlatformTransactionManager transactionManager, Clock clock) {
		this.settings = settings;
		this.identity = identity;
		this.tenants = tenants;
		this.users = users;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	@Override
	public void run(ApplicationArguments args) {
		try {
			ensureSuperAdmin();
		}
		catch (RuntimeException ex) {
			// The service still starts; the next start tries again.
			log.error("Could not create the super admin", ex);
		}
	}

	public Outcome ensureSuperAdmin() {
		if (!this.settings.configured()) {
			return Outcome.NOT_CONFIGURED;
		}
		if (this.users.existsByRole(UserRole.SUPER_ADMIN)) {
			log.info("A super admin already exists. Remove SUPERADMIN_PASSWORD from the settings.");
			return Outcome.ALREADY_EXISTS;
		}
		String email = this.settings.email().trim().toLowerCase(Locale.ROOT);
		if (this.users.existsByEmailIgnoreCase(email)) {
			log.error("{} already belongs to a company account. Choose an email that is not used yet.", email);
			return Outcome.REFUSED;
		}

		String name = this.settings.name() == null || this.settings.name().isBlank() ? "Platform Admin"
				: this.settings.name().trim().replaceAll("\\s+", " ");
		Tenant existing = this.tenants.findByPlatformTrue().orElse(null);
		UUID tenantId = existing != null ? existing.getId() : UUID.randomUUID();
		int space = name.indexOf(' ');

		String subject;
		try {
			subject = this.identity.createUser(new NewIdentityUser(email, this.settings.password(),
					space < 0 ? name : name.substring(0, space), space < 0 ? null : name.substring(space + 1), null,
					tenantId));
		}
		catch (IdentityUserAlreadyExistsException ex) {
			log.error("Asgardeo already has a user with the email {}. Use another email, or delete that user first.",
					email);
			return Outcome.REFUSED;
		}
		catch (IdentityRejectedException ex) {
			log.error("Asgardeo did not accept the super admin details: {}", ex.detail());
			return Outcome.REFUSED;
		}
		catch (IdentityProviderUnavailableException ex) {
			log.error("Asgardeo could not be reached, so the super admin was not created", ex);
			return Outcome.REFUSED;
		}

		Instant now = this.clock.instant();
		try {
			this.transaction.executeWithoutResult((status) -> {
				if (existing == null) {
					this.tenants.saveAndFlush(Tenant.platform(tenantId, PLATFORM_NAME, now));
				}
				TenantUser admin = new TenantUser(UUID.randomUUID(), subject, tenantId, email, name, null,
						UserRole.SUPER_ADMIN, UserStatus.ACTIVE, now);
				admin.markEmailVerified(now);
				this.users.saveAndFlush(admin);
			});
		}
		catch (RuntimeException ex) {
			try {
				this.identity.deleteUser(subject);
			}
			catch (RuntimeException undo) {
				log.error("Could not remove Asgardeo user {} after a failed setup; remove it by hand", subject, undo);
			}
			throw ex;
		}
		log.info("The super admin {} was created. Remove SUPERADMIN_PASSWORD from the settings now.", email);
		return Outcome.CREATED;
	}

}
