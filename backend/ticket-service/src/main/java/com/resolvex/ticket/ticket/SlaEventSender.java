package com.resolvex.ticket.ticket;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;

import com.resolvex.ticket.sla.SlaWorkflowClient;

/**
 * Sends the saved events to the SLA workflow. An event can arrive twice, for example when the answer got lost, so
 * the workflow must accept that.
 */
@Component
class SlaEventSender {

	private static final Logger log = LoggerFactory.getLogger(SlaEventSender.class);

	private static final Limit AT_ONCE = Limit.of(50);

	private final SlaEventRepository slaEvents;

	private final TicketAssignmentRepository assignments;

	private final SlaWorkflowClient workflow;

	private final Clock clock;

	/** So that a workflow that is down is logged once, not every few seconds. */
	private boolean unreachable;

	SlaEventSender(SlaEventRepository slaEvents, TicketAssignmentRepository assignments, SlaWorkflowClient workflow,
			Clock clock) {
		this.slaEvents = slaEvents;
		this.assignments = assignments;
		this.workflow = workflow;
		this.clock = clock;
	}

	@Scheduled(fixedDelayString = "${resolvex.sla-workflow.send-every}",
			initialDelayString = "${resolvex.sla-workflow.send-every}")
	void sendDue() {
		for (SlaEvent event : this.slaEvents.due(this.clock.instant(), AT_ONCE)) {
			try {
				send(event);
				this.slaEvents.deleteById(event.getId());
				this.unreachable = false;
			}
			catch (ResourceAccessException ex) {
				// Nobody is listening, so the others would fail as well. They all stay due.
				if (!this.unreachable) {
					log.warn("The SLA workflow cannot be reached. Events are kept and sent when it is back.");
				}
				this.unreachable = true;
				return;
			}
			catch (RuntimeException ex) {
				log.warn("The SLA workflow did not take {} of ticket {}: {}", event.getKind(),
						event.getTrackingCode(), ex.getMessage());
				event.refused(this.clock.instant());
				this.slaEvents.save(event);
			}
		}
	}

	private void send(SlaEvent event) {
		TicketAssignment assignment = this.assignments.findById(event.getAssignmentId()).orElseThrow();
		this.workflow.send(event.getTenantId(), event.getTrackingCode(),
				new SlaWorkflowClient.Message(event.getKind().name(), assignment.getId(), assignment.getClaimDueAt(),
						assignment.getResolveDueAt()));
	}

}
