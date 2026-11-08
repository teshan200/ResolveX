package com.resolvex.tenant.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.tenant.tenant.Tenant;
import com.resolvex.tenant.tenant.TenantRepository;
import com.resolvex.tenant.tenant.TenantStatus;

@SpringBootTest
@Transactional
class TenantUserRepositoryTests {

	@Autowired
	private TenantRepository tenants;

	@Autowired
	private TenantUserRepository users;

	@Test
	void findsAUserByTheirAsgardeoSubject() {
		Tenant tenant = this.tenants.saveAndFlush(
				new Tenant(UUID.randomUUID(), "Spice Garden", TenantStatus.ACTIVE, Instant.now()));
		this.users.saveAndFlush(new TenantUser(UUID.randomUUID(), "sub-123", tenant.getId(), "owner@example.com",
				"Marcus Vance", UserRole.TENANT_ADMIN, UserStatus.ACTIVE, Instant.now()));

		assertThat(this.users.findByAsgardeoSub("sub-123")).hasValueSatisfying((user) -> {
			assertThat(user.getTenantId()).isEqualTo(tenant.getId());
			assertThat(user.getRole()).isEqualTo(UserRole.TENANT_ADMIN);
			assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
		});
		assertThat(this.users.findByAsgardeoSub("someone-else")).isEmpty();
	}

}
