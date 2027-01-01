package com.resolvex.ticket.ticket;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.resolvex.ticket.common.ApiException;
import com.resolvex.ticket.org.OrgServiceClient;

/**
 * An employee's own tickets: the ones they have now and the last ones they had. A ticket that was never theirs is
 * answered like one that does not exist.
 */
@Service
class MyTicketsService {

	private static final int TITLE_LENGTH = 100;

	private final TicketRepository tickets;

	private final TicketAssignmentRepository assignments;

	private final TicketEventRepository events;

	private final OrgServiceClient org;

	MyTicketsService(TicketRepository tickets, TicketAssignmentRepository assignments, TicketEventRepository events,
			OrgServiceClient org) {
		this.tickets = tickets;
		this.assignments = assignments;
		this.events = events;
		this.org = org;
	}

	/** Tickets they have now first, then past ones; the latest first in each group. */
	MyTickets.TicketList list(UUID tenantId, String accessToken) {
		UUID me = this.org.me(accessToken).id();
		List<TicketAssignment> mine = new ArrayList<>(
				this.assignments.findByTenantIdAndEmployeeIdAndEndedAtIsNullOrderByAssignedAtDesc(tenantId, me));
		mine.addAll(this.assignments
			.findTop50ByTenantIdAndEmployeeIdAndEndedAtIsNotNullOrderByEndedAtDesc(tenantId, me));
		// Someone who had the same ticket twice sees it once, as it stands for them now.
		Map<String, TicketAssignment> latest = new LinkedHashMap<>();
		mine.forEach((assignment) -> latest.putIfAbsent(assignment.getTrackingCode(), assignment));
		Map<String, Ticket> byCode = this.tickets.findByTenantIdAndTrackingCodeIn(tenantId, latest.keySet())
			.stream()
			.collect(Collectors.toMap(Ticket::getTrackingCode, Function.identity()));
		return new MyTickets.TicketList(latest.values()
			.stream()
			.map((assignment) -> summary(byCode.get(assignment.getTrackingCode()), assignment))
			.toList());
	}

	MyTickets.Detail open(UUID tenantId, String accessToken, String trackingCode) {
		return detail(tenantId, this.org.me(accessToken).id(), trackingCode);
	}

	/** How one ticket stands for an employee. 404 when it was never theirs. */
	MyTickets.Detail detail(UUID tenantId, UUID me, String trackingCode) {
		List<TicketAssignment> everyone = this.assignments
			.findByTrackingCodeAndTenantIdOrderByAssignedAt(trackingCode, tenantId);
		TicketAssignment mine = null;
		TicketAssignment next = null;
		for (TicketAssignment assignment : everyone) {
			if (me.equals(assignment.getEmployeeId())) {
				mine = assignment;
				next = null;
			}
			else if (mine != null && next == null) {
				next = assignment;
			}
		}
		if (mine == null) {
			throw ApiException.notFound("Ticket not found");
		}
		Ticket ticket = this.tickets.findByTrackingCodeAndTenantId(trackingCode, tenantId).orElseThrow();
		return new MyTickets.Detail(summary(ticket, mine), ticket.getDescription(), ticket.getConfidence(),
				mine.getDesignation(), (next != null) ? new MyTickets.EscalatedTo(next.getEmployeeName(),
						next.getDesignation(), next.getAssignedAt()) : null,
				history(ticket, mine, me));
	}

	/** Once a ticket has left someone, what the next people write about it is no longer shown to them. */
	private List<MyTickets.HistoryLine> history(Ticket ticket, TicketAssignment mine, UUID me) {
		return this.events
			.findByTrackingCodeAndTenantIdOrderByIdDesc(ticket.getTrackingCode(), ticket.getTenantId())
			.stream()
			.filter((event) -> mine.getEndedAt() == null || !event.getHappenedAt().isAfter(mine.getEndedAt()))
			.map((event) -> new MyTickets.HistoryLine(event.getId(), event.getKind(), event.getActorName(),
					me.equals(event.getActorId()), event.getNote(), event.getHappenedAt()))
			.toList();
	}

	private static MyTickets.Summary summary(Ticket ticket, TicketAssignment mine) {
		return new MyTickets.Summary(ticket.getTrackingCode(), title(ticket.getDescription()), ticket.getPriority(),
				status(ticket, mine), ticket.getBranchName(), ticket.getServicePoint(), ticket.getSubmittedAt(),
				mine.getAssignedAt(), mine.getClaimedAt(), mine.getClaimDueAt(), mine.getResolveDueAt(),
				mine.getWarnAtPercent());
	}

	private static MyTickets.Status status(Ticket ticket, TicketAssignment mine) {
		if (mine.getEndReason() != null) {
			return (mine.getEndReason() == EndReason.ESCALATED) ? MyTickets.Status.ESCALATED
					: MyTickets.Status.RESOLVED;
		}
		return MyTickets.Status.valueOf(ticket.getStatus().name());
	}

	static String title(String description) {
		String line = description.strip().replaceAll("\\s+", " ");
		if (line.isEmpty()) {
			return null;
		}
		if (line.length() <= TITLE_LENGTH) {
			return line;
		}
		// Never cut an emoji in half.
		int end = Character.isHighSurrogate(line.charAt(TITLE_LENGTH - 2)) ? TITLE_LENGTH - 2 : TITLE_LENGTH - 1;
		return line.substring(0, end).stripTrailing() + "…";
	}

}
