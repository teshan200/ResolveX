package com.resolvex.tenant.user;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TenantUserRepository extends JpaRepository<TenantUser, UUID> {

	Optional<TenantUser> findByAsgardeoSub(String asgardeoSub);

	boolean existsByEmailIgnoreCase(String email);

	boolean existsByRole(UserRole role);

	Optional<TenantUser> findByEmailIgnoreCase(String email);

	Optional<TenantUser> findByEmployeeId(UUID employeeId);

	java.util.List<TenantUser> findByTenantIdAndRoleAndStatus(UUID tenantId, UserRole role, UserStatus status);

	java.util.List<TenantUser> findByTenantIdInOrderByCreatedAt(java.util.Collection<UUID> tenantIds);

}
