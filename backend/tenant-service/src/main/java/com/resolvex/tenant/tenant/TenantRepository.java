package com.resolvex.tenant.tenant;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TenantRepository extends JpaRepository<Tenant, UUID> {

	Optional<Tenant> findByPlatformTrue();

	/** Customer companies, newest first. The platform company is never one of them. */
	List<Tenant> findByPlatformFalseAndStatusNotOrderByCreatedAtDesc(TenantStatus status);

}
