package com.resolvex.tenant.schedule;

import java.time.DayOfWeek;
import java.time.LocalTime;

import com.fasterxml.jackson.annotation.JsonFormat;

/** One weekday as the web app receives it. Times are written as "09:00". */
record DayView(DayOfWeek day, boolean holiday, @JsonFormat(pattern = "HH:mm") LocalTime open,
		@JsonFormat(pattern = "HH:mm") LocalTime close) {
}
