package com.resolvex.ticket.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.resolvex.ticket.ai.AiServiceClient;
import com.resolvex.ticket.common.ApiException;
import com.resolvex.ticket.org.BranchHierarchy;
import com.resolvex.ticket.org.OrgServiceClient;
import com.resolvex.ticket.org.Person;
import com.resolvex.ticket.sla.SlaServiceClient;

/** What happens when a deadline passes, against the real database. Each test removes its own company's rows. */
@SpringBootTest(properties = { "resolvex.internal.api-key=test-internal-key", "resolvex.assignment.retry-every=1h" })
@AutoConfigureMockMvc
class EscalateTicketApiTests {

	private static final String CODE = "RX-ESC22222";

	private final UUID tenant = UUID.randomUUID();

	private final UUID branch = UUID.randomUUID();

	private final Person nimal = new Person(UUID.randomUUID(), "Nimal Perera");

	private final Person kamal = new Person(UUID.randomUUID(), "Kamal Silva");

	private final Person ruwan = new Person(UUID.randomUUID(), "Ruwan Dias");

	private UUID first;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TicketRepository tickets;

	@Autowired
	private TicketAssignmentRepository assignments;

	@Autowired
	private TicketEventRepository events;

	@Autowired
	private TicketWorkService work;

	@Autowired
	private JdbcTemplate jdbc;

	@MockitoBean
	private OrgServiceClient org;

	@MockitoBean
	private SlaServiceClient sla;

	@MockitoBean
	private AiServiceClient ai;

	@BeforeEach
	void nimalTheWaiterHasATicket() {
		when(this.org.available(any(), any(), any())).thenReturn(List.of());
		when(this.org.hierarchy(this.tenant, this.branch)).thenReturn(new BranchHierarchy(
				List.of(new BranchHierarchy.Level(1, List.of("Waiter")),
						new BranchHierarchy.Level(2, List.of("Head Waiter", "Head Chef")),
						new BranchHierarchy.Level(4, List.of("Branch Manager")))));
		when(this.org.me("nimal")).thenReturn(this.nimal);
		this.first = ticketWith("Waiter", 1, this.nimal);
	}

	@AfterEach
	void removeTheCompanysTickets() {
		this.jdbc.update("DELETE FROM tickets WHERE tenant_id = ?", this.tenant);
	}

	private UUID ticketWith(String designation, int level, Person person) {
		Instant now = Instant.now();
		Ticket ticket = this.tickets.saveAndFlush(new Ticket(CODE, this.tenant,
				new Ticket.Place(this.branch, "Kalutara", null), "Cold soup", Priority.HIGH,
				new Ticket.Findings(null, false, false, null), now, now));
		return this.assignments
			.saveAndFlush(new TicketAssignment(UUID.randomUUID(), ticket, designation, level, person.id(),
					person.name(), now))
			.getId();
	}

	private void available(String designation, Person... people) {
		when(this.org.available(this.tenant, this.branch, designation)).thenReturn(List.of(people));
	}

	private ResultActions passed(UUID company, UUID assignment, String missed) throws Exception {
		return this.mockMvc
			.perform(post("/internal/v1/tenants/{tenant}/tickets/{code}/deadline-passed", company, CODE)
				.header("X-Internal-Key", "test-internal-key")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"assignmentId\":\"%s\",\"missed\":\"%s\"}".formatted(assignment, missed)));
	}

	private void expect(ResultActions answer, String outcome) throws Exception {
		answer.andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value(outcome));
	}

	private TicketAssignment now() {
		return this.assignments.findByTrackingCodeAndTenantIdAndEndedAtIsNull(CODE, this.tenant).orElseThrow();
	}

	private List<EventKind> history() {
		return this.events.findByTrackingCodeAndTenantIdOrderByIdDesc(CODE, this.tenant)
			.stream()
			.map(TicketEvent::getKind)
			.toList();
	}

	@Test
	void anUnclaimedTicketMovesToTheMostRelevantRoleAbove() throws Exception {
		available("Head Waiter", this.kamal);
		available("Head Chef", this.ruwan);
		when(this.ai.chooseNext("Cold soup", "Waiter", 1, 2, List.of("Head Waiter", "Head Chef")))
			.thenReturn("Head Chef");

		expect(passed(this.tenant, this.first, "CLAIM"), "ESCALATED");

		assertThat(now().getEmployeeId()).isEqualTo(this.ruwan.id());
		assertThat(now().getDesignation()).isEqualTo("Head Chef");
		assertThat(now().getLevel()).isEqualTo(2);
		assertThat(this.assignments.findById(this.first).orElseThrow().getEndReason())
			.isEqualTo(EndReason.ESCALATED);
		assertThat(this.events.findByTrackingCodeAndTenantIdOrderByIdDesc(CODE, this.tenant))
			.extracting(TicketEvent::getNote)
			.containsExactly("Ruwan Dias (Head Chef)", "Not claimed in time");
	}

	@Test
	void aClaimedButUnresolvedTicketHasToBeClaimedAgainByTheNextPerson() throws Exception {
		available("Head Waiter", this.kamal);
		this.work.claim(this.tenant, "nimal", CODE);

		expect(passed(this.tenant, this.first, "RESOLVE"), "ESCALATED");

		assertThat(this.tickets.findById(CODE).orElseThrow().getStatus()).isEqualTo(TicketStatus.ASSIGNED);
		assertThat(now().getClaimedAt()).isNull();
		assertThat(now().getEmployeeId()).isEqualTo(this.kamal.id());
	}

	@Test
	void aTicketClaimedInTimeStaysAndSoDoesAResolvedOne() throws Exception {
		available("Head Waiter", this.kamal);
		this.work.claim(this.tenant, "nimal", CODE);
		expect(passed(this.tenant, this.first, "CLAIM").andExpect(jsonPath("$.assignmentId").value(this.first.toString())),
				"NOT_NEEDED");

		this.work.resolve(this.tenant, "nimal", CODE, new MyTicketRequests.Resolution("Replaced it"));
		expect(passed(this.tenant, this.first, "RESOLVE").andExpect(jsonPath("$.assignmentId").isEmpty()),
				"NOT_NEEDED");
		assertThat(history()).containsExactly(EventKind.RESOLVED, EventKind.CLAIMED);
	}

	@Test
	void theSameDeadlineReportedAgainDoesNotSkipALevel() throws Exception {
		available("Head Waiter", this.kamal);
		available("Branch Manager", this.ruwan);

		expect(passed(this.tenant, this.first, "CLAIM"), "ESCALATED");
		expect(passed(this.tenant, this.first, "CLAIM"), "NOT_NEEDED");
		assertThat(now().getEmployeeId()).isEqualTo(this.kamal.id());

		expect(passed(this.tenant, now().getId(), "CLAIM"), "ESCALATED");
		assertThat(now().getEmployeeId()).isEqualTo(this.ruwan.id());
	}

	@Test
	void aLevelWhereEveryoneIsAwayIsPassedOver() throws Exception {
		available("Branch Manager", this.ruwan);

		expect(passed(this.tenant, this.first, "CLAIM"), "ESCALATED");

		assertThat(now().getDesignation()).isEqualTo("Branch Manager");
	}

	@Test
	void whenNobodyAboveIsAvailableItStaysWithTheSamePerson() throws Exception {
		expect(passed(this.tenant, this.first, "CLAIM"), "NOBODY_AVAILABLE");

		assertThat(now().getEmployeeId()).isEqualTo(this.nimal.id());
		assertThat(history()).isEmpty();
	}

	@Test
	void theBranchManagerKeepsIt() throws Exception {
		removeTheCompanysTickets();
		UUID managers = ticketWith("Branch Manager", 4, this.ruwan);

		expect(passed(this.tenant, managers, "RESOLVE"), "AT_THE_TOP");

		assertThat(now().getEmployeeId()).isEqualTo(this.ruwan.id());
	}

	@Test
	void withoutTheAiSomeoneOfThatLevelStillGetsIt() throws Exception {
		available("Head Waiter", this.kamal);
		available("Head Chef", this.ruwan);
		when(this.ai.chooseNext(any(), any(), anyInt(), anyInt(), any())).thenThrow(new IllegalStateException("down"));

		expect(passed(this.tenant, this.first, "CLAIM"), "ESCALATED");

		assertThat(now().getLevel()).isEqualTo(2);
	}

	@Test
	void withoutOrgServiceNothingChangesAndTheCallerMayTryAgain() throws Exception {
		when(this.org.hierarchy(any(), any())).thenThrow(new IllegalStateException("down"));

		passed(this.tenant, this.first, "CLAIM").andExpect(status().isServiceUnavailable());

		assertThat(now().getId()).isEqualTo(this.first);
	}

	@Test
	void aClaimAndADeadlineAtTheSameMomentNeverBothWin() throws Exception {
		available("Head Waiter", this.kamal);
		for (int round = 0; round < 10; round++) {
			removeTheCompanysTickets();
			this.first = ticketWith("Waiter", 1, this.nimal);
			CountDownLatch start = new CountDownLatch(1);
			List<Future<Boolean>> won = new ArrayList<>();
			try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
				won.add(pool.submit(() -> {
					start.await();
					try {
						this.work.claim(this.tenant, "nimal", CODE);
						return true;
					}
					catch (ApiException ex) {
						return false;
					}
				}));
				won.add(pool.submit(() -> {
					start.await();
					return passed(this.tenant, this.first, "CLAIM").andReturn()
						.getResponse()
						.getContentAsString()
						.contains("\"ESCALATED\"");
				}));
				start.countDown();
			}
			boolean claimed = won.get(0).get();
			assertThat(won.get(1).get()).isEqualTo(!claimed);
			assertThat(now().getEmployeeId()).isEqualTo(claimed ? this.nimal.id() : this.kamal.id());
		}
	}

	@Test
	void anotherCompanyOrAMissingFieldIsRefused() throws Exception {
		passed(UUID.randomUUID(), this.first, "CLAIM").andExpect(status().isNotFound());
		passed(this.tenant, this.first, "LUNCH").andExpect(status().isBadRequest());
		this.mockMvc
			.perform(post("/internal/v1/tenants/{tenant}/tickets/{code}/deadline-passed", this.tenant, CODE)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
			.andExpect(status().isUnauthorized());
	}

}
