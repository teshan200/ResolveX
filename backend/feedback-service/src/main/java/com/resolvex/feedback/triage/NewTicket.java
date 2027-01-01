package com.resolvex.feedback.triage;

import java.time.Instant;
import java.util.UUID;

/**
 * A classified complaint, as ticket-service takes it. The customer's contact details are never part of it.
 *
 * @param servicePoint the name of the QR code the customer scanned, for example a table
 * @param description the customer's answers; empty when they sent only a photo or contact details
 */
public record NewTicket(String trackingCode, UUID branchId, String branchName, String servicePoint,
		String description, Priority priority, String designation, int level, String accusedDesignation,
		boolean againstBranchManager, boolean needsReview, Double confidence, Instant submittedAt) {

}
