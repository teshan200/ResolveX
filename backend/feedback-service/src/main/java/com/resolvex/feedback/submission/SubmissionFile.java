package com.resolvex.feedback.submission;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A photo a customer uploaded. The file itself lives in the file storage; this row only says where and what it is. */
@Entity
@Table(name = "submission_files")
public class SubmissionFile {

	@Id
	private UUID id;

	@Column(name = "submission_id", nullable = false, updatable = false)
	private UUID submissionId;

	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	@Column(name = "question_id", nullable = false, updatable = false)
	private String questionId;

	@Column(name = "storage_key", nullable = false, updatable = false)
	private String storageKey;

	@Column(name = "content_type", nullable = false, updatable = false)
	private String contentType;

	@Column(name = "size_bytes", nullable = false, updatable = false)
	private long sizeBytes;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected SubmissionFile() {
	}

	public SubmissionFile(UUID id, UUID submissionId, UUID tenantId, String questionId, String storageKey,
			String contentType, long sizeBytes, Instant createdAt) {
		this.id = id;
		this.submissionId = submissionId;
		this.tenantId = tenantId;
		this.questionId = questionId;
		this.storageKey = storageKey;
		this.contentType = contentType;
		this.sizeBytes = sizeBytes;
		this.createdAt = createdAt;
	}

	public UUID getId() {
		return this.id;
	}

	public UUID getSubmissionId() {
		return this.submissionId;
	}

	public UUID getTenantId() {
		return this.tenantId;
	}

	public String getQuestionId() {
		return this.questionId;
	}

	public String getStorageKey() {
		return this.storageKey;
	}

	public String getContentType() {
		return this.contentType;
	}

	public long getSizeBytes() {
		return this.sizeBytes;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

}
