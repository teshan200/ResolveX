package com.resolvex.ticket.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.ResourceAccessException;

import com.resolvex.ticket.org.BranchHierarchy;
import com.resolvex.ticket.org.OrgServiceClient;
import com.resolvex.ticket.org.Person;
import com.resolvex.ticket.sla.SlaPolicy;
import com.resolvex.ticket.sla.SlaServiceClient;
import com.resolvex.ticket.sla.SlaWorkflowClient;

/** Deadlines and what the SLA workflow is told, against the real database. Only the other services are replaced. */
@SpringBootTest
class SlaDeadlineTests {

	private static final String CODE = "RX-SLA22222";

	private final UUID tenant = UUID.randomUUID();

	private final Person nimal = new Person(UUID.randomUUID(), "Nimal Perera");

	private final Person kamal = new Person(UUID.randomUUID(), "Kamal Silva");

	/** What reached the workflow, as "KIND whose". */
	private final List<String> received = new ArrayList<>();

	@Autowired
	private TicketCreationService creation;

	@Autowired
	private TicketWorkService work;

	@Autowired
	private TicketEscalationService escalation;

	@Autowired
	private SlaDeadlineService deadlines;

	@Autowired
	private SlaEventSender sender;

	@Autowired
	private MyTicketsService myTickets;

	@Autowired
	private TicketAssignmentRepository assignments;

	@Autowired
	private JdbcTemplate jdbc;

	@MockitoBean
	private OrgServiceClient org;

	@MockitoBean
	private SlaServiceClient sla;

	@MockitoBean
	private SlaWorkflowClient workflow;

	@BeforeEach
	void nimalIsAWaiterAndKamalHisHeadWaiter() {
		when(this.org.hierarchy(any(), any())).thenReturn(new BranchHierarchy(
				List.of(new BranchHierarchy.Level(1, List.of("Waiter")),
						new BranchHierarchy.Level(2, List.of("Head Waiter")))));
		when(this.org.available(any(), any(), eq("Waiter"))).thenReturn(List.of(this.nimal));
		when(this.org.available(any(), any(), eq("Head Waiter"))).thenReturn(List.of(this.kamal));
		when(this.org.me("nimal")).thenReturn(this.nimal);
		slaServiceAnswers();
		workflowListens();
	}

	@AfterEach
	void removeTheCompanysTickets() {
		this.jdbc.update("DELETE FROM tickets WHERE tenant_id = ?", this.tenant);
	}

	private void slaServiceAnswers() {
		doReturn(new SlaPolicy("High", 15, 45, 80)).when(this.sla).policy(this.tenant, "HIGH");
	}

	private void workflowListens() {
		doAnswer((call) -> {
			SlaWorkflowClient.Message message = call.getArgument(2);
			TicketAssignment about = this.assignments.findById(message.assignmentId()).orElseThrow();
			assertThat(message.claimDueAt()).isEqualTo(about.getClaimDueAt());
			this.received.add(message.kind() + " " + about.getEmployeeName().split(" ")[0]);
			return null;
		}).when(this.workflow).send(any(), any(), any());
	}

	private void complaint() {
		this.creation.create(this.tenant, new NewTicketBody(CODE, UUID.randomUUID(), "Kalutara", null, "Cold soup",
				Priority.HIGH, "Waiter", 1, null, false, false, 0.9, Instant.now()));
	}

	private TicketAssignment now() {
		return this.assignments.findByTrackingCodeAndTenantIdAndEndedAtIsNull(CODE, this.tenant).orElseThrow();
	}

	private void sendAll() {
		for (int i = 0; i < 6; i++) {
			this.sender.sendDue();
		}
	}

	private int waitingToBeSent() {
		return this.jdbc.queryForObject("SELECT count(*) FROM sla_events WHERE tenant_id = ?", Integer.class,
				this.tenant);
	}

	@Test
	void theDeadlinesCountFromTheAssignmentAndTheAppGetsThem() {
		complaint();

		TicketAssignment given = now();
		assertThat(Duration.between(given.getAssignedAt(), given.getClaimDueAt())).hasMinutes(15);
		assertThat(Duration.between(given.getAssignedAt(), given.getResolveDueAt())).hasMinutes(45);
		MyTickets.Summary shown = this.myTickets.list(this.tenant, "nimal").tickets().getFirst();
		assertThat(shown.claimDueAt()).isEqualTo(given.getClaimDueAt());
		assertThat(shown.resolveDueAt()).isEqualTo(given.getResolveDueAt());
		assertThat(shown.warnAtPercent()).isEqualTo(80);
	}

	@Test
	void theWorkflowHearsAboutEveryStepInOrderAndOnce() {
		complaint();
		this.work.claim(this.tenant, "nimal", CODE);
		this.work.claim(this.tenant, "nimal", CODE);
		this.work.resolve(this.tenant, "nimal", CODE, new MyTicketRequests.Resolution("Replaced it"));

		sendAll();

		assertThat(this.received).containsExactly("ASSIGNED Nimal", "CLAIMED Nimal", "ENDED Nimal");
		assertThat(waitingToBeSent()).isZero();
	}

	@Test
	void theNextPersonGetsNewDeadlinesAndTimers() {
		complaint();
		TicketAssignment first = now();

		this.escalation.deadlinePassed(this.tenant, CODE, first.getId(), TicketEscalationService.Missed.CLAIM);
		sendAll();

		assertThat(now().getEmployeeId()).isEqualTo(this.kamal.id());
		assertThat(now().getClaimDueAt()).isAfter(first.getClaimDueAt());
		assertThat(this.received).containsExactly("ASSIGNED Nimal", "ENDED Nimal", "ASSIGNED Kamal");
	}

	@Test
	void whileSlaServiceIsDownTheTicketIsGivenAndGetsItsDeadlinesLater() {
		doThrow(new IllegalStateException("down")).when(this.sla).policy(any(), any());
		complaint();
		this.work.claim(this.tenant, "nimal", CODE);
		assertThat(now().getEmployeeId()).isEqualTo(this.nimal.id());
		assertThat(now().getClaimDueAt()).isNull();
		assertThat(waitingToBeSent()).isZero();

		slaServiceAnswers();
		this.deadlines.startMissing();
		this.deadlines.startMissing();
		sendAll();

		assertThat(Duration.between(now().getAssignedAt(), now().getResolveDueAt())).hasMinutes(45);
		assertThat(this.received).containsExactly("ASSIGNED Nimal", "CLAIMED Nimal");
	}

	@Test
	void whileTheWorkflowIsDownEverythingIsKept() {
		doThrow(new ResourceAccessException("refused")).when(this.workflow).send(any(), any(), any());
		complaint();
		this.work.claim(this.tenant, "nimal", CODE);
		sendAll();
		assertThat(waitingToBeSent()).isEqualTo(2);

		workflowListens();
		sendAll();

		assertThat(this.received).containsExactly("ASSIGNED Nimal", "CLAIMED Nimal");
		assertThat(waitingToBeSent()).isZero();
	}

	@Test
	void aRefusedEventIsTriedAgainLaterAndTheNextOneWaitsForIt() {
		doThrow(new IllegalStateException("500")).when(this.workflow).send(any(), any(), any());
		complaint();
		this.work.claim(this.tenant, "nimal", CODE);
		this.sender.sendDue();

		workflowListens();
		sendAll();
		assertThat(this.received).as("its turn has not come yet").isEmpty();

		this.jdbc.update("UPDATE sla_events SET next_try_at = now() WHERE tenant_id = ?", this.tenant);
		sendAll();
		assertThat(this.received).containsExactly("ASSIGNED Nimal", "CLAIMED Nimal");
	}

}
