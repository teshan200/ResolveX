package com.resolvex.ai.api;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** What a caller sends: the customer's words and the branch's hierarchy. No names or contact details. */
public record TriageBody(
		@NotBlank(message = "Text is required") @Size(max = 5000, message = "Text is too long") String text,
		@NotEmpty(message = "A hierarchy is required") @Size(max = 10,
				message = "Too many levels") List<@NotNull @Valid Level> levels) {

	public record Level(@Min(value = 1, message = "A level number starts at 1") int level,
			@NotEmpty(message = "A level needs a designation") @Size(max = 40,
					message = "Too many designations") List<@NotBlank @Size(max = 100) String> designations) {
	}

}
