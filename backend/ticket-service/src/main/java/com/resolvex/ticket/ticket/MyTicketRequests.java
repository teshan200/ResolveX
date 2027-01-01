package com.resolvex.ticket.ticket;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** What the mobile app sends about an employee's own ticket. The lengths are the ones its forms allow. */
final class MyTicketRequests {

	private MyTicketRequests() {
	}

	/** The statuses an employee can move a claimed ticket between. */
	enum ProgressStatus {

		CLAIMED, IN_PROGRESS

	}

	/** @param note what the employee did; optional when the status changes */
	record Progress(@NotNull(message = "The status is required") ProgressStatus status,
			@Size(max = 250, message = "The note can have up to 250 characters") String note) {
	}

	/** @param reason one of the app's reasons, for example "Needs a management decision" */
	record Escalation(@NotBlank(message = "The reason is required") @Size(max = 100,
			message = "The reason can have up to 100 characters") String reason,
			@NotBlank(message = "Say what happened") @Size(max = 500,
					message = "The note can have up to 500 characters") String note) {
	}

	record Resolution(@NotBlank(message = "Say how it was resolved") @Size(max = 500,
			message = "The note can have up to 500 characters") String note) {
	}

}
