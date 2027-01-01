package com.resolvex.ticket.ticket;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A classified complaint, as feedback-service sends it. The customer's contact details are never part of it.
 *
 * @param description what the customer answered; empty when they sent only a photo
 * @param designation the role triage chose, at {@code level} of the company's hierarchy
 */
public record NewTicketBody(
		@NotNull(message = "The tracking code is required") @Pattern(regexp = "RX-[A-HJ-NP-Z2-9]{8}",
				message = "This is not a tracking code") String trackingCode,
		@NotNull(message = "The branch is required") UUID branchId,
		@NotBlank(message = "The branch name is required") @Size(max = 120,
				message = "The branch name is too long") String branchName,
		@Size(max = 120, message = "The service point is too long") String servicePoint,
		@NotNull(message = "The description is required") @Size(max = 5000,
				message = "The description is too long") String description,
		@NotNull(message = "The priority is required") Priority priority,
		@NotBlank(message = "The designation is required") @Size(max = 100,
				message = "The designation is too long") String designation,
		@NotNull(message = "The level is required") @Min(value = 1,
				message = "A level number starts at 1") Integer level,
		@Size(max = 100, message = "The designation is too long") String accusedDesignation,
		@NotNull(message = "Say whether it is against the branch manager") Boolean againstBranchManager,
		@NotNull(message = "Say whether it needs a review") Boolean needsReview,
		@DecimalMin(value = "0", message = "The confidence is from 0 to 1") @DecimalMax(value = "1",
				message = "The confidence is from 0 to 1") Double confidence,
		@NotNull(message = "The time it was submitted is required") Instant submittedAt) {

}
