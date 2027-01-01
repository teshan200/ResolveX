package com.resolvex.ticket.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

import com.resolvex.ticket.common.ApiException;
import com.resolvex.ticket.identity.Caller;
import com.resolvex.ticket.identity.TenantServiceClient;
import com.resolvex.ticket.org.OrgServiceClient;
import com.resolvex.ticket.org.Person;

/** What a staff member sees in the app, against the real database. Each test rolls back. */
@SpringBootTest(properties = "resolvex.assignment.retry-every=1h")
@AutoConfigureMockMvc
@Transactional
class MyTicketsApiTests {

	private static final String LIST = "/api/v1/my-tickets";

	private static final Instant START = Instant.now().minus(3, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);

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
	private TicketEventRepository events;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private EntityManager entityManager;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	@MockitoBean
	private TenantServiceClient tenantService;

	@MockitoBean
	private OrgServiceClient org;

	@BeforeEach
	void nimalIsSignedIn() {
		when(this.jwtDecoder.decode(any())).thenReturn(Jwt.withTokenValue("token")
			.header("alg", "RS256")
			.subject("staff-sub")
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(600))
			.build());
		signIn(this.tenant, this.nimal);
	}

	private void signIn(UUID company, Person person) {
		when(this.tenantService.whoIs(any(), any()))
			.thenReturn(new Caller("staff-sub", "s@spicegarden.lk", person.name(), company, "STAFF", true));
		when(this.org.me("token")).thenReturn(person);
	}

	private ResultActions read(String path) throws Exception {
		return this.mockMvc.perform(get(path).header("Authorization", "Bearer token"));
	}

	private static Instant minute(int minute) {
		return START.plus(minute, ChronoUnit.MINUTES);
	}

	private Ticket ticket(String code, UUID company) {
		return this.tickets.saveAndFlush(new Ticket(code, company,
				new Ticket.Place(UUID.randomUUID(), "Kalutara", "Table 7"), "Your feedback: The soup\nwas cold",
				Priority.HIGH, new Ticket.Findings("Waiter", false, false, 0.8), START, START));
	}

	private TicketAssignment give(Ticket ticket, Person person, String designation, int level, int minute) {
		return this.assignments.saveAndFlush(new TicketAssignment(UUID.randomUUID(), ticket, designation, level,
				person.id(), person.name(), minute(minute)));
	}

	private void end(TicketAssignment assignment, EndReason reason, int minute) {
		this.jdbc.update("UPDATE ticket_assignments SET ended_at = ?, end_reason = ? WHERE id = ?",
				Timestamp.from(minute(minute)), reason.name(), assignment.getId());
		this.entityManager.clear();
	}

	@Test
	void showsTheirOwnTicketsOnlyWithCurrentOnesFirst() throws Exception {
		TicketAssignment done = give(ticket("RX-DNE22222", this.tenant), this.nimal, "Waiter", 1, 30);
		end(done, EndReason.RESOLVED, 40);
		give(ticket("RX-FRST2222", this.tenant), this.nimal, "Waiter", 1, 10);
		give(ticket("RX-SCND2222", this.tenant), this.nimal, "Waiter", 1, 20);
		give(ticket("RX-KAMA2222", this.tenant), this.kamal, "Waiter", 1, 25);

		read(LIST).andExpect(status().isOk())
			.andExpect(jsonPath("$.tickets[*].trackingCode", contains("RX-SCND2222", "RX-FRST2222", "RX-DNE22222")))
			.andExpect(jsonPath("$.tickets[*].status", contains("ASSIGNED", "ASSIGNED", "RESOLVED")))
			.andExpect(jsonPath("$.tickets[0].title").value("Your feedback: The soup was cold"))
			.andExpect(jsonPath("$.tickets[0].priority").value("HIGH"))
			.andExpect(jsonPath("$.tickets[0].servicePoint").value("Table 7"))
			.andExpect(jsonPath("$.tickets[0].assignedAt").value(minute(20).toString()));
	}

	@Test
	void someoneWithoutTicketsGetsAnEmptyList() throws Exception {
		read(LIST).andExpect(status().isOk()).andExpect(jsonPath("$.tickets", hasSize(0)));
	}

	@Test
	void anOpenedTicketHasItsTextAndHistory() throws Exception {
		Ticket ticket = ticket("RX-FRST2222", this.tenant);
		give(ticket, this.nimal, "Waiter", 1, 1);
		this.events.saveAndFlush(TicketEvent.bySystem(ticket, EventKind.CREATED, null, minute(0)));
		this.events.saveAndFlush(TicketEvent.by(this.nimal.id(), this.nimal.name(), ticket, EventKind.PROGRESS,
				"New soup on its way", minute(5)));

		read(LIST + "/RX-FRST2222").andExpect(status().isOk())
			.andExpect(jsonPath("$.ticket.trackingCode").value("RX-FRST2222"))
			.andExpect(jsonPath("$.description").value("Your feedback: The soup\nwas cold"))
			.andExpect(jsonPath("$.designation").value("Waiter"))
			.andExpect(jsonPath("$.escalatedTo").isEmpty())
			.andExpect(jsonPath("$.history[*].kind", contains("PROGRESS", "CREATED")))
			.andExpect(jsonPath("$.history[*].byMe", contains(true, false)))
			.andExpect(jsonPath("$.history[0].note").value("New soup on its way"))
			.andExpect(jsonPath("$.history[1].actor").isEmpty());
	}

	@Test
	void afterAnEscalationTheyStillSeeItButNotWhatTheNextPersonWrites() throws Exception {
		Ticket ticket = ticket("RX-FRST2222", this.tenant);
		end(give(ticket, this.nimal, "Waiter", 1, 1), EndReason.ESCALATED, 10);
		give(ticket, this.kamal, "Head Waiter", 2, 10);
		this.events.saveAndFlush(TicketEvent.bySystem(ticket, EventKind.ESCALATED, "Not claimed in time", minute(10)));
		this.events.saveAndFlush(TicketEvent.by(this.kamal.id(), this.kamal.name(), ticket, EventKind.PROGRESS,
				"Talked to Nimal", minute(15)));

		read(LIST).andExpect(jsonPath("$.tickets[*].status", contains("ESCALATED")));
		read(LIST + "/RX-FRST2222").andExpect(status().isOk())
			.andExpect(jsonPath("$.escalatedTo.name").value("Kamal Silva"))
			.andExpect(jsonPath("$.escalatedTo.designation").value("Head Waiter"))
			.andExpect(jsonPath("$.history[*].kind", contains("ESCALATED")));

		signIn(this.tenant, this.kamal);
		read(LIST + "/RX-FRST2222").andExpect(jsonPath("$.ticket.status").value("ASSIGNED"))
			.andExpect(jsonPath("$.history[*].kind", contains("PROGRESS", "ESCALATED")));
	}

	@Test
	void aTicketThatIsNotTheirsLooksLikeOneThatDoesNotExist() throws Exception {
		give(ticket("RX-KAMA2222", this.tenant), this.kamal, "Waiter", 1, 1);
		UUID otherCompany = UUID.randomUUID();
		give(ticket("RX-THER2222", otherCompany), this.nimal, "Waiter", 1, 1);

		for (String code : new String[] { "RX-KAMA2222", "RX-THER2222", "RX-NNE22222", "nonsense" }) {
			read(LIST + "/" + code).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Ticket not found"));
		}
		read(LIST).andExpect(jsonPath("$.tickets", hasSize(0)));
	}

	@Test
	void whenOrgServiceIsDownTheAppIsToldToTryAgain() throws Exception {
		when(this.org.me("token")).thenThrow(ApiException.serviceUnavailable("Try again"));

		read(LIST).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.status").value(503));
	}

	@Test
	void aLongTextIsCutForTheTitle() {
		assertThat(MyTicketsService.title("a".repeat(100))).hasSize(100).doesNotContain("…");
		assertThat(MyTicketsService.title("a".repeat(101))).hasSize(100).endsWith("a…");
		assertThat(MyTicketsService.title("a".repeat(98) + "😡".repeat(5))).isEqualTo("a".repeat(98) + "…");
		assertThat(MyTicketsService.title(" ")).isNull();
	}

}
