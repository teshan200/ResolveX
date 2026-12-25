package com.resolvex.tenant.user;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface TenantUserRepository extends JpaRepository<TenantUser, UUID> {

	Optional<TenantUser> findByAsgardeoSub(String asgardeoSub);

	/** Notes that this person is using ResolveX, unless that was already noted after {@code staleBefore}. */
	@Modifying
	@Transactional
	@Query(value = "update tenant_users set last_seen_at = :now where asgardeo_sub = :sub "
			+ "and (last_seen_at is null or last_seen_at < :staleBefore)", nativeQuery = true)
	void seen(String sub, Instant now, Instant staleBefore);

	boolean existsByEmailIgnoreCase(String email);

	boolean existsByRole(UserRole role);

	Optional<TenantUser> findByEmailIgnoreCase(String email);

	Optional<TenantUser> findByEmployeeId(UUID employeeId);

	java.util.List<TenantUser> findByTenantIdAndRoleAndStatus(UUID tenantId, UserRole role, UserStatus status);

	java.util.List<TenantUser> findByTenantIdInOrderByCreatedAt(java.util.Collection<UUID> tenantIds);

}
