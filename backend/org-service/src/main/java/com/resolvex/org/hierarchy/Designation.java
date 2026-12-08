package com.resolvex.org.hierarchy;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A job title the company has defined, for example "Head Waiter". It sits on one level, or is unused. */
@Entity
@Table(name = "designations")
public class Designation {

	@Id
	private UUID id;

	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	@Column(nullable = false)
	private String name;

	/** The level it is placed on, or null while unused. */
	@Column(name = "level_number")
	private Integer levelNumber;

	@Column(nullable = false)
	private int position;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected Designation() {
	}

	public Designation(UUID id, UUID tenantId, String name, Integer levelNumber, int position, Instant createdAt) {
		this.id = id;
		this.tenantId = tenantId;
		this.name = name;
		this.levelNumber = levelNumber;
		this.position = position;
		this.createdAt = createdAt;
	}

	public UUID getId() {
		return this.id;
	}

	public UUID getTenantId() {
		return this.tenantId;
	}

	public String getName() {
		return this.name;
	}

	public Integer getLevelNumber() {
		return this.levelNumber;
	}

	public int getPosition() {
		return this.position;
	}

	public void place(Integer levelNumber, int position) {
		this.levelNumber = levelNumber;
		this.position = position;
	}

}
