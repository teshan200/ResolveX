package com.resolvex.ai.api;

import java.util.List;

import com.resolvex.ai.api.TriageBody.Level;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The complaint, the role that has it now, and the branch's hierarchy. No names or contact details. */
public record EscalationBody(
		@NotBlank(message = "Text is required") @Size(max = 5000, message = "Text is too long") String text,
		@NotBlank(message = "The current designation is required") @Size(max = 100,
				message = "The designation is too long") String fromDesignation,
		@NotNull(message = "The current level is required") @Min(value = 1,
				message = "A level number starts at 1") Integer fromLevel,
		@NotEmpty(message = "A hierarchy is required") @Size(max = 10,
				message = "Too many levels") List<@NotNull @Valid Level> levels) {

}
