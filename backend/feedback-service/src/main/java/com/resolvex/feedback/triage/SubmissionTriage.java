package com.resolvex.feedback.triage;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** What triage decided about one submission. It starts as PENDING and is completed once. */
@Entity
@Table(name = "submission_triage")
public class SubmissionTriage {

	@Id
	@Column(name = "submission_id")
	private UUID submissionId;

	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private TriageStatus status;

	@Enumerated(EnumType.STRING)
	private Sentiment sentiment;

	@Enumerated(EnumType.STRING)
	private Priority priority;

	private Double confidence;

	@Column(name = "needs_review", nullable = false)
	private boolean needsReview;

	@Column(nullable = false)
	private int attempts;

	@Column(name = "next_attempt_at")
	private Instant nextAttemptAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "triaged_at")
	private Instant triagedAt;

	protected SubmissionTriage() {
	}

	/** How long the request that saved a submission has to classify it before the retry job may take it over. */
	static final Duration FIRST_RETRY = Duration.ofMinutes(1);

	/** A submission waiting to be classified. */
	public SubmissionTriage(UUID submissionId, UUID tenantId, Instant now) {
		this.submissionId = submissionId;
		this.tenantId = tenantId;
		this.status = TriageStatus.PENDING;
		this.nextAttemptAt = now.plus(FIRST_RETRY);
		this.createdAt = now;
	}

	public void complete(Sentiment sentiment, Priority priority, Double confidence, boolean needsReview, Instant now) {
		this.status = TriageStatus.DONE;
		this.sentiment = sentiment;
		this.priority = priority;
		this.confidence = confidence;
		this.needsReview = needsReview;
		this.nextAttemptAt = null;
		this.triagedAt = now;
	}

	/** An attempt did not work; try again at the given time. */
	public void retryAt(Instant next) {
		this.attempts++;
		this.nextAttemptAt = next;
	}

	public UUID getSubmissionId() {
		return this.submissionId;
	}

	public UUID getTenantId() {
		return this.tenantId;
	}

	public TriageStatus getStatus() {
		return this.status;
	}

	public Sentiment getSentiment() {
		return this.sentiment;
	}

	public Priority getPriority() {
		return this.priority;
	}

	public Double getConfidence() {
		return this.confidence;
	}

	public boolean isNeedsReview() {
		return this.needsReview;
	}

	public int getAttempts() {
		return this.attempts;
	}

	public Instant getNextAttemptAt() {
		return this.nextAttemptAt;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

	public Instant getTriagedAt() {
		return this.triagedAt;
	}

}
