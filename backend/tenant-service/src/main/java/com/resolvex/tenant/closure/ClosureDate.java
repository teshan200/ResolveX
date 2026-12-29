package com.resolvex.tenant.closure;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

/** A date on which a company is closed, all day or for some hours. */
@Entity
@Table(name = "closure_dates")
class ClosureDate {

	@Id
	private UUID id;

	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	@Column(name = "closed_on", nullable = false)
	private LocalDate date;

	@Column(name = "all_day", nullable = false)
	private boolean allDay;

	@Column(nullable = false, length = 200)
	private String remarks;

	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "closure_periods", joinColumns = @JoinColumn(name = "closure_id"))
	private List<ClosurePeriod> periods = new ArrayList<>();

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected ClosureDate() {
	}

	ClosureDate(UUID tenantId, ClosureDetails details, Instant now) {
		this.id = UUID.randomUUID();
		this.tenantId = tenantId;
		this.createdAt = now;
		change(details, now);
	}

	void change(ClosureDetails details, Instant now) {
		this.date = details.date();
		this.allDay = details.allDay();
		this.remarks = details.remarks();
		this.periods.clear();
		this.periods.addAll(details.periods());
		this.updatedAt = now;
	}

	UUID getId() {
		return this.id;
	}

	LocalDate getDate() {
		return this.date;
	}

	boolean isAllDay() {
		return this.allDay;
	}

	String getRemarks() {
		return this.remarks;
	}

	/** Earliest first. */
	List<ClosurePeriod> getPeriods() {
		return this.periods.stream().sorted(Comparator.comparing(ClosurePeriod::from)).toList();
	}

}
