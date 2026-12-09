package com.resolvex.feedback.qr;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Every query here is limited to one tenant, except {@link #findByPublicCode}, which is the customer's way in: the
 * public code in the QR link is long and random, so knowing it is the permission to open that one code.
 */
public interface QrCodeRepository extends JpaRepository<QrCode, UUID>, JpaSpecificationExecutor<QrCode> {

	/** A code of this tenant. Another tenant's code is not found, the same as one that does not exist. */
	Optional<QrCode> findByIdAndTenantId(UUID id, UUID tenantId);

	Optional<QrCode> findByPublicCode(String publicCode);

	List<QrCode> findByTenantId(UUID tenantId);

	List<QrCode> findByTenantIdAndBranchId(UUID tenantId, UUID branchId);

	long countByTenantIdAndDisplayIdStartingWith(UUID tenantId, String prefix);

	boolean existsByTenantIdAndDisplayId(UUID tenantId, String displayId);

	boolean existsByTenantIdAndBranchIdAndNameIgnoreCase(UUID tenantId, UUID branchId, String name);

}
