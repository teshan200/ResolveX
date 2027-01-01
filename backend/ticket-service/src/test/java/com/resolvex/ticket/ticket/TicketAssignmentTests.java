package com.resolvex.ticket.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.resolvex.ticket.ai.AiServiceClient;
import com.resolvex.ticket.org.BranchHierarchy;
import com.resolvex.ticket.org.OrgServiceClient;
import com.resolvex.ticket.org.Person;
import com.resolvex.ticket.sla.SlaServiceClient;

/** Who gets a new ticket, against the real database. Only org-service is replaced. */
@SpringBootTest(properties = "resolvex.assignment.retry-every=1h")
class TicketAssignmentTests {

	private final UUID tenant = UUID.randomUUID();

	private final UUID branch = UUID.randomUUID();

	private final Person nimal = new Person(UUID.randomUUID(), "Nimal Perera");

	private final Person kamal = new Person(UUID.randomUUID(), "Kamal Silva");

	private final Person ruwan = new Person(UUID.randomUUID(), "Ruwan Dias");

	private int codes;

	@Autowired
	private TicketCreationService creation;

	@Autowired
	private TicketAssignmentService assignment;

	@Autowired
	private TicketAssignmentRepository assignments;

	@Autowired
	private TicketEventRepository events;

	@Autowired
	private JdbcTemplate jdbc;

	@MockitoBean
	private OrgServiceClient org;

	@MockitoBean
	private SlaServiceClient sla;

	@MockitoBean
	private AiServiceClient ai;

	@BeforeEach
	void aBranchWhereNobodyIsAvailable() {
		when(this.org.available(any(), any(), any())).thenReturn(List.of());
		when(this.org.hierarchy(this.tenant, this.branch)).thenReturn(new BranchHierarchy(
				List.of(new BranchHierarchy.Level(1, List.of("Waiter")),
						new BranchHierarchy.Level(2, List.of("Head Waiter", "Head Chef")),
						new BranchHierarchy.Level(3, List.of("Floor Supervisor")),
						new BranchHierarchy.Level(4, List.of("Branch Manager")))));
	}

	@AfterEach
	void removeTheCompanysTickets() {
		this.jdbc.update("DELETE FROM tickets WHERE tenant_id = ?", this.tenant);
	}

	private void available(String designation, Person... people) {
		when(this.org.available(eq(this.tenant), eq(this.branch), eq(designation))).thenReturn(List.of(people));
	}

	private synchronized String nextCode() {
		return "RX-TEST22" + (char) ('A' + this.codes / 8) + (char) ('2' + this.codes++ % 8);
	}

	private String complaintFor(String designation, int level) {
		String code = nextCode();
		this.creation.create(this.tenant,
				new NewTicketBody(code, this.branch, "Kalutara", null, "Cold soup", Priority.HIGH, designation, level,
						null, false, false, 0.9, Instant.now()));
		return code;
	}

	private TicketAssignment now(String code) {
		return this.assignments.findByTrackingCodeAndTenantIdAndEndedAtIsNull(code, this.tenant).orElseThrow();
	}

	private void makeDue() {
		this.jdbc.update("UPDATE ticket_assignments SET next_try_at = now() - interval '1 second' WHERE tenant_id = ?"
				+ " AND next_try_at IS NOT NULL", this.tenant);
	}

	@Test
	void aTicketGoesToSomeoneOfItsRoleAndTheHistorySaysWho() {
		available("Waiter", this.nimal);

		String code = complaintFor("Waiter", 1);

		assertThat(now(code).getEmployeeId()).isEqualTo(this.nimal.id());
		assertThat(now(code).getEmployeeName()).isEqualTo("Nimal Perera");
		assertThat(now(code).getNextTryAt()).isNull();
		TicketEvent latest = this.events.findByTrackingCodeAndTenantIdOrderByIdDesc(code, this.tenant).getFirst();
		assertThat(latest.getKind()).isEqualTo(EventKind.ASSIGNED);
		assertThat(latest.getNote()).isEqualTo("Nimal Perera (Waiter)");
	}

	@Test
	void ticketsAreSpreadEvenlyAndAFinishedOneNoLongerCounts() {
		available("Waiter", this.nimal, this.kamal);
		String first = complaintFor("Waiter", 1);
		String second = complaintFor("Waiter", 1);
		assertThat(now(first).getEmployeeId()).isNotEqualTo(now(second).getEmployeeId());

		// Whoever had the first ticket is done with it, so they are the least busy.
		UUID free = now(first).getEmployeeId();
		this.jdbc.update("UPDATE ticket_assignments SET ended_at = now(), end_reason = 'RESOLVED'"
				+ " WHERE tracking_code = ?", first);
		assertThat(now(complaintFor("Waiter", 1)).getEmployeeId()).isEqualTo(free);
	}

	@Test
	void whenTheWholeRoleIsAwayTheNearestLevelWithSomeoneGetsIt() {
		available("Head Chef", this.kamal);
		available("Branch Manager", this.ruwan);

		TicketAssignment given = now(complaintFor("Waiter", 1));

		assertThat(given.getEmployeeId()).isEqualTo(this.kamal.id());
		assertThat(given.getDesignation()).isEqualTo("Head Chef");
		assertThat(given.getLevel()).isEqualTo(2);
	}

	@Test
	void whenThatLevelHasSeveralRolesTheMostRelevantOneIsChosen() {
		available("Head Waiter", this.nimal);
		available("Head Chef", this.kamal);
		when(this.ai.chooseNext("Cold soup", "Waiter", 1, 2, List.of("Head Waiter", "Head Chef")))
			.thenReturn("Head Chef");

		for (int i = 0; i < 3; i++) {
			assertThat(now(complaintFor("Waiter", 1)).getEmployeeId()).isEqualTo(this.kamal.id());
		}
	}

	@Test
	void itNeverGoesDownALevel() {
		available("Waiter", this.nimal);

		String code = complaintFor("Floor Supervisor", 3);

		assertThat(now(code).getEmployeeId()).isNull();
		assertThat(now(code).getDesignation()).isEqualTo("Floor Supervisor");
	}

	@Test
	void aWaitingTicketIsGivenOnceSomeoneIsBack() {
		String code = complaintFor("Waiter", 1);
		assertThat(now(code).getEmployeeId()).isNull();
		available("Waiter", this.nimal);

		this.assignment.assignWaiting();
		assertThat(now(code).getEmployeeId()).as("its turn has not come yet").isNull();

		makeDue();
		this.assignment.assignWaiting();
		assertThat(now(code).getEmployeeId()).isEqualTo(this.nimal.id());
	}

	@Test
	void whenOrgServiceIsDownTheTicketIsKeptAndTriedAgain() {
		when(this.org.available(any(), any(), any())).thenThrow(new IllegalStateException("down"));

		String code = complaintFor("Waiter", 1);

		assertThat(now(code).getEmployeeId()).isNull();
		assertThat(now(code).getNextTryAt()).isAfter(Instant.now());
	}

	@Test
	void aComplaintAboutTheManagerIsNeverGivenToAnEmployee() {
		available("Branch Manager", this.ruwan);

		String code = complaintFor("Tenant Admin", 5);
		makeDue();
		this.assignment.assignWaiting();

		assertThat(now(code).getEmployeeId()).isNull();
		assertThat(now(code).getNextTryAt()).isNull();
		verifyNoInteractions(this.org);
	}

	@Test
	void tryingAgainDoesNotMoveATicketSomeoneHas() {
		available("Waiter", this.nimal);
		String code = complaintFor("Waiter", 1);
		available("Waiter", this.kamal);

		this.assignment.assign(code, this.tenant);

		assertThat(now(code).getEmployeeId()).isEqualTo(this.nimal.id());
	}

	@Test
	void ticketsArrivingTogetherAreStillSpreadEvenly() throws Exception {
		available("Waiter", this.nimal, this.kamal);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<String>> created = new ArrayList<>();
		try (ExecutorService pool = Executors.newFixedThreadPool(6)) {
			for (int i = 0; i < 6; i++) {
				created.add(pool.submit(() -> {
					start.await();
					return complaintFor("Waiter", 1);
				}));
			}
			start.countDown();
		}
		List<UUID> owners = new ArrayList<>();
		for (Future<String> code : created) {
			owners.add(now(code.get()).getEmployeeId());
		}
		assertThat(owners).filteredOn(this.nimal.id()::equals).hasSize(3);
		assertThat(owners).filteredOn(this.kamal.id()::equals).hasSize(3);
	}

}
