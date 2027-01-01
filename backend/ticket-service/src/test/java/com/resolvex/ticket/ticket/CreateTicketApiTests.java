package com.resolvex.ticket.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.resolvex.ticket.org.OrgServiceClient;

/** Creating tickets with the internal key, against the real database. Each test removes its own company's rows. */
@SpringBootTest(properties = { "resolvex.internal.api-key=test-internal-key", "resolvex.assignment.retry-every=1h" })
@AutoConfigureMockMvc
class CreateTicketApiTests {

	private static final String URL = "/internal/v1/tenants/{tenant}/tickets";

	private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

	private final UUID tenant = UUID.randomUUID();

	private final UUID branch = UUID.randomUUID();

	private final String code = newCode();

	@Autowired
	private MockMvc mockMvc;

	/** Finds nobody here. Choosing the employee has its own tests. */
	@MockitoBean
	private OrgServiceClient org;

	@Autowired
	private TicketRepository tickets;

	@Autowired
	private TicketAssignmentRepository assignments;

	@Autowired
	private TicketEventRepository events;

	@Autowired
	private JdbcTemplate jdbc;

	@AfterEach
	void removeTheCompanysTickets() {
		this.jdbc.update("DELETE FROM tickets WHERE tenant_id = ?", this.tenant);
	}

	private static String newCode() {
		StringBuilder code = new StringBuilder("RX-");
		UUID.randomUUID().toString().replace("-", "").substring(0, 8).chars()
			.forEach((c) -> code.append(ALPHABET.charAt(c % ALPHABET.length())));
		return code.toString();
	}

	private String complaint() {
		return """
				{"trackingCode":"%s","branchId":"%s","branchName":"Kalutara","servicePoint":"Table 7",
				 "description":"Your feedback: The soup was cold","priority":"HIGH","designation":"Head Waiter",
				 "level":2,"accusedDesignation":"Waiter / Waitress","againstBranchManager":false,
				 "needsReview":false,"confidence":0.8,"submittedAt":"2027-01-01T09:59:00Z"}
				""".formatted(this.code, this.branch);
	}

	private ResultActions send(UUID company, String body) throws Exception {
		return this.mockMvc.perform(post(URL, company).header("X-Internal-Key", "test-internal-key")
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private int count(String table) {
		return this.jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE tenant_id = ?", Integer.class,
				this.tenant);
	}

	@Test
	void aComplaintBecomesATicketWithItsRoleAndHistory() throws Exception {
		send(this.tenant, complaint()).andExpect(status().isCreated())
			.andExpect(jsonPath("$.trackingCode").value(this.code));

		Ticket ticket = this.tickets.findByTrackingCodeAndTenantId(this.code, this.tenant).orElseThrow();
		assertThat(ticket.getStatus()).isEqualTo(TicketStatus.ASSIGNED);
		assertThat(ticket.getPriority()).isEqualTo(Priority.HIGH);
		assertThat(ticket.getBranchId()).isEqualTo(this.branch);
		assertThat(ticket.getAccusedDesignation()).isEqualTo("Waiter / Waitress");
		assertThat(ticket.getSubmittedAt()).isEqualTo(Instant.parse("2027-01-01T09:59:00Z"));

		TicketAssignment first = this.assignments
			.findByTrackingCodeAndTenantIdAndEndedAtIsNull(this.code, this.tenant)
			.orElseThrow();
		assertThat(first.getDesignation()).isEqualTo("Head Waiter");
		assertThat(first.getLevel()).isEqualTo(2);
		assertThat(this.events.findByTrackingCodeAndTenantIdOrderByIdDesc(this.code, this.tenant))
			.extracting(TicketEvent::getKind)
			.containsExactly(EventKind.CREATED);
	}

	@Test
	void sendingItAgainChangesNothing() throws Exception {
		send(this.tenant, complaint()).andExpect(status().isCreated());
		send(this.tenant, complaint().replace("HIGH", "NORMAL")).andExpect(status().isOk())
			.andExpect(jsonPath("$.trackingCode").value(this.code));

		assertThat(this.tickets.findById(this.code).orElseThrow().getPriority()).isEqualTo(Priority.HIGH);
		assertThat(count("ticket_assignments")).isEqualTo(1);
		assertThat(count("ticket_events")).isEqualTo(1);
	}

	@Test
	void theSameComplaintSentAtTheSameMomentMakesOneTicket() throws Exception {
		int senders = 4;
		CountDownLatch start = new CountDownLatch(1);
		Callable<Integer> sender = () -> {
			start.await();
			return send(this.tenant, complaint()).andReturn().getResponse().getStatus();
		};
		try (ExecutorService pool = Executors.newFixedThreadPool(senders)) {
			List<Future<Integer>> answers = IntStream.range(0, senders)
				.mapToObj((i) -> pool.submit(sender))
				.toList();
			start.countDown();
			List<Integer> statuses = new ArrayList<>();
			for (Future<Integer> answer : answers) {
				statuses.add(answer.get());
			}
			assertThat(statuses).containsExactlyInAnyOrder(201, 200, 200, 200);
		}
		assertThat(count("tickets")).isEqualTo(1);
		assertThat(count("ticket_assignments")).isEqualTo(1);
		assertThat(count("ticket_events")).isEqualTo(1);
	}

	@Test
	void aCodeAnotherCompanyUsesIsAConflict() throws Exception {
		send(this.tenant, complaint()).andExpect(status().isCreated());

		send(UUID.randomUUID(), complaint()).andExpect(status().isConflict())
			.andExpect(jsonPath("$.errors.trackingCode").exists());
		assertThat(this.tickets.findById(this.code).orElseThrow().getTenantId()).isEqualTo(this.tenant);
	}

	@Test
	void aPhotoWithoutWordsIsStillATicket() throws Exception {
		send(this.tenant, complaint().replace("Your feedback: The soup was cold", "")
			.replace("\"confidence\":0.8", "\"confidence\":null")
			.replace("\"servicePoint\":\"Table 7\",", "")).andExpect(status().isCreated());
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
			"level":2          | "level":0           | level
			"Head Waiter"      | " "                 | designation
			"Kalutara"         | null                | branchName
			"confidence":0.8   | "confidence":1.5    | confidence
			"needsReview":false| "needsReview":null  | needsReview
			"trackingCode":"RX-| "trackingCode":"#1- | trackingCode
			""")
	void aWrongFieldIsNamedAndNothingIsSaved(String right, String wrong, String field) throws Exception {
		send(this.tenant, complaint().replace(right, wrong)).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors." + field).exists());
		assertThat(count("tickets")).isZero();
	}

	@Test
	void anUnknownPriorityIsRefused() throws Exception {
		send(this.tenant, complaint().replace("HIGH", "URGENT")).andExpect(status().isBadRequest());
	}

	@Test
	void withoutTheKeyNothingIsCreated() throws Exception {
		this.mockMvc
			.perform(post(URL, this.tenant).contentType(MediaType.APPLICATION_JSON).content(complaint()))
			.andExpect(status().isUnauthorized());
		assertThat(count("tickets")).isZero();
	}

}
