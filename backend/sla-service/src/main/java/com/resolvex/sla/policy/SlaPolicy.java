package com.resolvex.sla.policy;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/** The targets one company has set for one priority. */
@Entity
@Table(name = "sla_policies")
@IdClass(SlaPolicyId.class)
public class SlaPolicy {

	@Id
	@Column(name = "tenant_id")
	private UUID tenantId;

	@Id
	@Enumerated(EnumType.STRING)
	private Priority priority;

	@Column(name = "acknowledge_minutes")
	private int acknowledgeMinutes;

	@Column(name = "resolve_minutes")
	private int resolveMinutes;

	@Column(name = "warn_at_percent")
	private int warnAtPercent;

	@Column(name = "updated_at")
	private Instant updatedAt;

	@Column(name = "updated_by")
	private String updatedBy;

	protected SlaPolicy() {
	}

	/** Applies new targets. A row that does not change keeps its earlier editor and time. */
	public void change(int newAcknowledge, int newResolve, int newWarnAt, String editor, Instant when) {
		if (newAcknowledge == this.acknowledgeMinutes && newResolve == this.resolveMinutes
				&& newWarnAt == this.warnAtPercent) {
			return;
		}
		this.acknowledgeMinutes = newAcknowledge;
		this.resolveMinutes = newResolve;
		this.warnAtPercent = newWarnAt;
		this.updatedBy = editor;
		this.updatedAt = when;
	}

	public Priority getPriority() {
		return this.priority;
	}

	public int getAcknowledgeMinutes() {
		return this.acknowledgeMinutes;
	}

	public int getResolveMinutes() {
		return this.resolveMinutes;
	}

	public int getWarnAtPercent() {
		return this.warnAtPercent;
	}

}
