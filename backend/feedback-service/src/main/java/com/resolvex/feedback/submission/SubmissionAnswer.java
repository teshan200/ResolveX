package com.resolvex.feedback.submission;

import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * The answer to one question. {@code value} holds JSON text, because its shape depends on the question type: a
 * number for a rating, a string for text, a list for tiles, an object for contact details.
 */
@Entity
@Table(name = "submission_answers")
public class SubmissionAnswer {

	@Id
	private UUID id;

	@Column(name = "submission_id", nullable = false, updatable = false)
	private UUID submissionId;

	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	@Column(name = "question_id", nullable = false, updatable = false)
	private String questionId;

	@Column(name = "question_type", nullable = false, updatable = false)
	private String questionType;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, updatable = false, columnDefinition = "jsonb")
	private String value;

	protected SubmissionAnswer() {
	}

	public SubmissionAnswer(UUID id, UUID submissionId, UUID tenantId, String questionId, String questionType,
			String value) {
		this.id = id;
		this.submissionId = submissionId;
		this.tenantId = tenantId;
		this.questionId = questionId;
		this.questionType = questionType;
		this.value = value;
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

	public String getQuestionType() {
		return this.questionType;
	}

	/** The answer as JSON text, for example {@code 4}, {@code "Great"} or {@code ["Food","Service"]}. */
	public String getValue() {
		return this.value;
	}

}
