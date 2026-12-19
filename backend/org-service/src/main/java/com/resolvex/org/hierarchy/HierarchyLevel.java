package com.resolvex.org.hierarchy;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An ordinary level of a company's hierarchy. Level 1 is the lowest. */
@Entity
@Table(name = "hierarchy_levels")
public class HierarchyLevel {

	@Id
	private UUID id;

	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	@Column(name = "level_number", nullable = false)
	private int number;

	@Column(nullable = false)
	private String name;

	protected HierarchyLevel() {
	}

	public HierarchyLevel(UUID id, UUID tenantId, int number, String name) {
		this.id = id;
		this.tenantId = tenantId;
		this.number = number;
		this.name = name;
	}

	public UUID getId() {
		return this.id;
	}

	public UUID getTenantId() {
		return this.tenantId;
	}

	public int getNumber() {
		return this.number;
	}

	public String getName() {
		return this.name;
	}

}
