package com.resolvex.feedback.form;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * One version of a form: a name and the ordered questions. Only a draft can change. Publishing freezes it, so
 * customer answers always point to the exact questions they saw.
 */
@Entity
@Table(name = "form_versions")
public class FormVersion {

	@Id
	private UUID id;

	@Column(name = "form_id", nullable = false, updatable = false)
	private UUID formId;

	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	@Column(nullable = false, updatable = false)
	private int number;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private VersionState state;

	@Column(nullable = false)
	private String name;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "jsonb")
	private List<FormQuestion> questions;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "published_at")
	private Instant publishedAt;

	@Column(name = "retired_at")
	private Instant retiredAt;

	protected FormVersion() {
	}

	private FormVersion(UUID id, UUID formId, UUID tenantId, int number, String name, List<FormQuestion> questions,
			Instant now) {
		this.id = id;
		this.formId = formId;
		this.tenantId = tenantId;
		this.number = number;
		this.state = VersionState.DRAFT;
		this.name = name;
		this.questions = List.copyOf(questions);
		this.createdAt = now;
		this.updatedAt = now;
	}

	/** A new draft. The first version of a form is number 1; a later draft copies the live version's questions. */
	public static FormVersion draft(UUID formId, UUID tenantId, int number, String name, List<FormQuestion> questions,
			Instant now) {
		return new FormVersion(UUID.randomUUID(), formId, tenantId, number, name, questions, now);
	}

	public UUID getId() {
		return this.id;
	}

	public UUID getFormId() {
		return this.formId;
	}

	public UUID getTenantId() {
		return this.tenantId;
	}

	public int getNumber() {
		return this.number;
	}

	public VersionState getState() {
		return this.state;
	}

	public String getName() {
		return this.name;
	}

	public List<FormQuestion> getQuestions() {
		return List.copyOf(this.questions);
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

	public Instant getUpdatedAt() {
		return this.updatedAt;
	}

	public Instant getPublishedAt() {
		return this.publishedAt;
	}

	public Instant getRetiredAt() {
		return this.retiredAt;
	}

	public boolean isDraft() {
		return this.state == VersionState.DRAFT;
	}

	/** Replaces the name and questions of a draft (autosave). A published or retired version never changes. */
	public void replaceContent(String name, List<FormQuestion> questions, Instant now) {
		requireState(VersionState.DRAFT, "Only a draft can be edited");
		this.name = name;
		this.questions = List.copyOf(questions);
		this.updatedAt = now;
	}

	/** Makes this draft the live version. */
	public void publish(Instant now) {
		requireState(VersionState.DRAFT, "Only a draft can be published");
		this.state = VersionState.PUBLISHED;
		this.publishedAt = now;
		this.updatedAt = now;
	}

	/** A newer version went live; this one stays for the answers that were given to it. */
	public void retire(Instant now) {
		requireState(VersionState.PUBLISHED, "Only the live version can be retired");
		this.state = VersionState.RETIRED;
		this.retiredAt = now;
		this.updatedAt = now;
	}

	private void requireState(VersionState expected, String message) {
		if (this.state != expected) {
			throw new IllegalStateException(message + " (version " + this.number + " is " + this.state + ")");
		}
	}

}
