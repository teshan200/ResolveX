package com.resolvex.feedback.qr;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface QrScanRepository extends JpaRepository<QrScan, UUID> {

	/** Pairs of QR code id and the number of scans since the given time, for the codes of one tenant. */
	@Query("select s.qrCodeId, count(s) from QrScan s where s.tenantId = :tenantId and s.qrCodeId in :ids "
			+ "and s.scannedAt >= :since group by s.qrCodeId")
	List<Object[]> countSince(UUID tenantId, Collection<UUID> ids, Instant since);

}
