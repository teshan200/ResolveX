package com.resolvex.feedback.qr;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One time a customer opened a QR code. */
@Entity
@Table(name = "qr_scans")
public class QrScan {

	@Id
	private UUID id;

	@Column(name = "qr_code_id", nullable = false, updatable = false)
	private UUID qrCodeId;

	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	@Column(name = "scanned_at", nullable = false, updatable = false)
	private Instant scannedAt;

	protected QrScan() {
	}

	public QrScan(UUID id, UUID qrCodeId, UUID tenantId, Instant scannedAt) {
		this.id = id;
		this.qrCodeId = qrCodeId;
		this.tenantId = tenantId;
		this.scannedAt = scannedAt;
	}

	public UUID getId() {
		return this.id;
	}

	public UUID getQrCodeId() {
		return this.qrCodeId;
	}

	public UUID getTenantId() {
		return this.tenantId;
	}

	public Instant getScannedAt() {
		return this.scannedAt;
	}

}
