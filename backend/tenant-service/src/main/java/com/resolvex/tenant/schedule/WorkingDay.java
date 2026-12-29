package com.resolvex.tenant.schedule;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** One weekday of a company's weekly schedule. */
@Entity
@Table(name = "working_days")
@IdClass(WorkingDayId.class)
class WorkingDay {

	@Id
	@Column(name = "tenant_id")
	private UUID tenantId;

	@Id
	@Column(name = "day_of_week")
	@JdbcTypeCode(SqlTypes.SMALLINT)
	private int dayOfWeek;

	@Column(nullable = false)
	private boolean holiday;

	@Column(name = "opens_at", nullable = false)
	private LocalTime opensAt;

	@Column(name = "closes_at", nullable = false)
	private LocalTime closesAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected WorkingDay() {
	}

	WorkingDay(UUID tenantId, int dayOfWeek) {
		this.tenantId = tenantId;
		this.dayOfWeek = dayOfWeek;
	}

	void change(boolean holiday, LocalTime opensAt, LocalTime closesAt, Instant now) {
		this.holiday = holiday;
		this.opensAt = opensAt;
		this.closesAt = closesAt;
		this.updatedAt = now;
	}

	int getDayOfWeek() {
		return this.dayOfWeek;
	}

	boolean isHoliday() {
		return this.holiday;
	}

	LocalTime getOpensAt() {
		return this.opensAt;
	}

	LocalTime getClosesAt() {
		return this.closesAt;
	}

}
