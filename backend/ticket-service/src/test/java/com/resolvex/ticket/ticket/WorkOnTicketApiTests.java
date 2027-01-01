package com.resolvex.ticket.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.resolvex.ticket.identity.Caller;
import com.resolvex.ticket.identity.TenantServiceClient;
import com.resolvex.ticket.org.BranchHierarchy;
import com.resolvex.ticket.org.OrgServiceClient;
import com.resolvex.ticket.org.Person;
import com.resolvex.ticket.sla.SlaServiceClient;

/** Claiming, updating and resolving, against the real database. Each test removes its own company's rows. */
@SpringBootTest(properties = "resolvex.assignment.retry-every=1h")
@AutoConfigureMockMvc
class WorkOnTicketApiTests {

	private static final String CODE = "RX-WRK22222";

	private final UUID tenant = UUID.randomUUID();

	private final Person nimal = new Person(UUID.randomUUID(), "Nimal Perera");

	private final Person kamal = new Person(UUID.randomUUID(), "Kamal Silva");

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TicketRepository tickets;

	@Autowired
	private TicketAssignmentRepository assignments;

	@Autowired
	private JdbcTemplate jdbc;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	@MockitoBean
	private TenantServiceClient tenantService;

	@MockitoBean
	private OrgServiceClient org;

	@MockitoBean
	private SlaServiceClient sla;

	@BeforeEach
	void nimalHasATicket() {
		when(this.jwtDecoder.decode(any())).thenReturn(Jwt.withTokenValue("token")
			.header("alg", "RS256")
			.subject("staff-sub")
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(600))
			.build());
		signIn(this.nimal);
		Instant now = Instant.now();
		Ticket ticket = this.tickets.saveAndFlush(new Ticket(CODE, this.tenant,
				new Ticket.Place(UUID.randomUUID(), "Kalutara", null), "Cold soup", Priority.HIGH,
				new Ticket.Findings(null, false, false, null), now, now));
		this.assignments.saveAndFlush(new TicketAssignment(UUID.randomUUID(), ticket, "Waiter", 1, this.nimal.id(),
				this.nimal.name(), now));
	}

	@AfterEach
	void removeTheCompanysTickets() {
		this.jdbc.update("DELETE FROM tickets WHERE tenant_id = ?", this.tenant);
	}

	private void signIn(Person person) {
		when(this.tenantService.whoIs(any(), any()))
			.thenReturn(new Caller("staff-sub", "s@spicegarden.lk", person.name(), this.tenant, "STAFF", true));
		when(this.org.me("token")).thenReturn(person);
	}

	private ResultActions act(String action, String body) throws Exception {
		return this.mockMvc.perform(post("/api/v1/my-tickets/" + CODE + "/" + action)
			.header("Authorization", "Bearer token")
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private ResultActions claim() throws Exception {
		return act("claim", "");
	}

	private ResultActions progress(String status, String note) throws Exception {
		return act("progress", "{\"status\":\"%s\",\"note\":\"%s\"}".formatted(status, note));
	}

	private ResultActions resolve(String note) throws Exception {
		return act("resolve", "{\"note\":\"%s\"}".formatted(note));
	}

	private ResultActions escalate(String note) throws Exception {
		return act("escalate", "{\"reason\":\"Needs a management decision\",\"note\":\"%s\"}".formatted(note));
	}

	private void kamalIsAbove(boolean available) {
		when(this.org.hierarchy(any(), any())).thenReturn(new BranchHierarchy(
				List.of(new BranchHierarchy.Level(1, List.of("Waiter")),
						new BranchHierarchy.Level(2, List.of("Head Waiter")))));
		when(this.org.available(any(), any(), any())).thenReturn(available ? List.of(this.kamal) : List.of());
	}

	private void escalated() {
		this.jdbc.update("UPDATE ticket_assignments SET ended_at = now(), end_reason = 'ESCALATED'"
				+ " WHERE tracking_code = ?", CODE);
	}

	private List<String> history() {
		return this.jdbc.queryForList("SELECT kind FROM ticket_events WHERE tracking_code = ? ORDER BY id",
				String.class, CODE);
	}

	@Test
	void aTicketIsClaimedWorkedOnAndResolved() throws Exception {
		claim().andExpect(status().isOk())
			.andExpect(jsonPath("$.ticket.status").value("CLAIMED"))
			.andExpect(jsonPath("$.ticket.claimedAt").isNotEmpty());
		progress("IN_PROGRESS", " New soup on its way ").andExpect(status().isOk())
			.andExpect(jsonPath("$.ticket.status").value("IN_PROGRESS"))
			.andExpect(jsonPath("$.history[0].note").value("New soup on its way"));
		resolve("Replaced it").andExpect(status().isOk())
			.andExpect(jsonPath("$.ticket.status").value("RESOLVED"))
			.andExpect(jsonPath("$.history[*].kind", contains("RESOLVED", "PROGRESS", "CLAIMED")))
			.andExpect(jsonPath("$.history[0].actor").value("Nimal Perera"))
			.andExpect(jsonPath("$.history[0].byMe").value(true));

		assertThat(this.tickets.findById(CODE).orElseThrow().getResolvedAt()).isNotNull();
		// Resolved tickets no longer count as open work.
		assertThat(this.assignments.workloads(this.tenant, List.of(this.nimal.id())).getFirst().open()).isZero();
	}

	@Test
	void claimingOrResolvingTwiceIsTheSameAsOnce() throws Exception {
		claim().andExpect(status().isOk());
		claim().andExpect(status().isOk());
		resolve("Replaced it").andExpect(status().isOk());
		resolve("Replaced it").andExpect(status().isOk()).andExpect(jsonPath("$.ticket.status").value("RESOLVED"));

		assertThat(history()).containsExactly("CLAIMED", "RESOLVED");
	}

	@Test
	void claimsAtTheSameMomentCountOnce() throws Exception {
		CountDownLatch start = new CountDownLatch(1);
		List<Future<Integer>> answers = new ArrayList<>();
		try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
			for (int i = 0; i < 4; i++) {
				answers.add(pool.submit(() -> {
					start.await();
					return claim().andReturn().getResponse().getStatus();
				}));
			}
			start.countDown();
		}
		for (Future<Integer> answer : answers) {
			assertThat(answer.get()).isEqualTo(200);
		}
		assertThat(history()).containsExactly("CLAIMED");
	}

	@Test
	void itMustBeClaimedFirst() throws Exception {
		progress("IN_PROGRESS", "x").andExpect(status().isConflict())
			.andExpect(jsonPath("$.message").value("Claim this ticket first"));
		resolve("x").andExpect(status().isConflict());
		assertThat(history()).isEmpty();
	}

	@Test
	void onceEscalatedTheFirstPersonCanNoLongerChangeIt() throws Exception {
		claim().andExpect(status().isOk());
		escalated();

		claim().andExpect(status().isConflict())
			.andExpect(jsonPath("$.message").value("This ticket has been escalated to someone else"));
		progress("IN_PROGRESS", "x").andExpect(status().isConflict());
		resolve("x").andExpect(status().isConflict());
		assertThat(history()).containsExactly("CLAIMED");
	}

	@Test
	void aTicketTheyCannotResolveGoesToTheNextLevel() throws Exception {
		kamalIsAbove(true);
		claim();

		escalate(" Guest wants a refund ").andExpect(status().isOk())
			.andExpect(jsonPath("$.ticket.status").value("ESCALATED"))
			.andExpect(jsonPath("$.escalatedTo.name").value("Kamal Silva"))
			.andExpect(jsonPath("$.escalatedTo.designation").value("Head Waiter"))
			.andExpect(jsonPath("$.history[1].kind").value("ESCALATED"))
			.andExpect(jsonPath("$.history[1].byMe").value(true))
			.andExpect(jsonPath("$.history[1].note").value("Needs a management decision: Guest wants a refund"));
		// Sent again after a lost connection: it does not move up another level.
		escalate("Guest wants a refund").andExpect(status().isOk());
		assertThat(history()).containsExactly("CLAIMED", "ESCALATED", "ASSIGNED");

		signIn(this.kamal);
		claim().andExpect(status().isOk())
			.andExpect(jsonPath("$.history[2].note").value("Needs a management decision: Guest wants a refund"));
	}

	@Test
	void whenNobodyCanTakeOverTheyKeepItAndAreTold() throws Exception {
		claim();
		kamalIsAbove(false);
		escalate("x").andExpect(status().isConflict())
			.andExpect(jsonPath("$.message")
				.value("Nobody at a higher level is available right now. Try again in a few minutes."));

		when(this.org.hierarchy(any(), any()))
			.thenReturn(new BranchHierarchy(List.of(new BranchHierarchy.Level(1, List.of("Waiter")))));
		escalate("x").andExpect(status().isConflict())
			.andExpect(jsonPath("$.message").value("There is no higher level to escalate to"));
		assertThat(history()).containsExactly("CLAIMED");
	}

	@Test
	void onlyTheirOwnClaimedTicketCanBeEscalatedAndOnlyWithANote() throws Exception {
		kamalIsAbove(true);
		escalate("x").andExpect(status().isConflict())
			.andExpect(jsonPath("$.message").value("Claim this ticket first"));
		claim();
		escalate(" ").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.note").exists());
		escalate("a".repeat(501)).andExpect(status().isBadRequest());
		signIn(this.kamal);
		escalate("x").andExpect(status().isNotFound());
		signIn(this.nimal);
		resolve("Replaced it");
		escalate("x").andExpect(status().isConflict())
			.andExpect(jsonPath("$.message").value("This ticket is already resolved"));
		assertThat(history()).containsExactly("CLAIMED", "RESOLVED");
	}

	@Test
	void aResolvedTicketCannotBeUpdated() throws Exception {
		claim();
		resolve("Replaced it");

		progress("IN_PROGRESS", "x").andExpect(status().isConflict())
			.andExpect(jsonPath("$.message").value("This ticket is already resolved"));
	}

	@Test
	void someoneElsesTicketCannotBeTouched() throws Exception {
		signIn(this.kamal);

		claim().andExpect(status().isNotFound());
		progress("IN_PROGRESS", "x").andExpect(status().isNotFound());
		resolve("x").andExpect(status().isNotFound());
		assertThat(this.tickets.findById(CODE).orElseThrow().getStatus()).isEqualTo(TicketStatus.ASSIGNED);
	}

	@Test
	void theNotesAreChecked() throws Exception {
		claim();

		progress("CLAIMED", " ").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.note").exists());
		progress("IN_PROGRESS", "a".repeat(251)).andExpect(status().isBadRequest());
		progress("RESOLVED", "x").andExpect(status().isBadRequest());
		resolve(" ").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.note").exists());
		resolve("a".repeat(501)).andExpect(status().isBadRequest());
		assertThat(history()).containsExactly("CLAIMED");

		progress("IN_PROGRESS", "").andExpect(status().isOk());
		this.mockMvc.perform(get("/api/v1/my-tickets").header("Authorization", "Bearer token"))
			.andExpect(jsonPath("$.tickets[0].status").value("IN_PROGRESS"));
	}

}
