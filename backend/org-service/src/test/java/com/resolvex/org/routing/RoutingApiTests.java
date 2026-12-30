package com.resolvex.org.routing;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.resolvex.org.branch.Branch;
import com.resolvex.org.branch.BranchRepository;
import com.resolvex.org.branch.BranchStatus;
import com.resolvex.org.hierarchy.DesignationRepository;
import com.resolvex.org.hierarchy.HierarchyLevelRepository;

/** Real database. Seeding a hierarchy commits on its own, so what is created here is removed afterwards. */
@SpringBootTest(properties = "resolvex.internal.api-key=test-internal-key")
@AutoConfigureMockMvc
class RoutingApiTests {

	private final UUID tenant = UUID.randomUUID();

	private final UUID branch = UUID.randomUUID();

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private BranchRepository branches;

	@Autowired
	private HierarchyLevelRepository levels;

	@Autowired
	private DesignationRepository designations;

	@Autowired
	private PlatformTransactionManager transactions;

	@BeforeEach
	void aBranch() {
		this.branches.save(new Branch(this.branch, this.tenant, "Kandy", "1 Temple Road", "0812000000",
				"kandy@spicegarden.lk", BranchStatus.ACTIVE, Instant.now()));
	}

	@AfterEach
	void removeWhatWasCreated() {
		new TransactionTemplate(this.transactions).executeWithoutResult((status) -> {
			this.branches.deleteById(this.branch);
			this.designations.deleteAll(this.designations.findByTenantId(this.tenant));
			this.levels.deleteAllForTenant(this.tenant);
		});
	}

	private ResultActions read(UUID company, UUID ofBranch) throws Exception {
		return this.mockMvc
			.perform(get("/internal/v1/tenants/{tenant}/branches/{branch}/routing-hierarchy", company, ofBranch)
				.header("X-Internal-Key", "test-internal-key"));
	}

	@Test
	void listsTheLevelsLowestFirstWithTheBranchManagerOnTop() throws Exception {
		read(this.tenant, this.branch).andExpect(status().isOk())
			.andExpect(jsonPath("$.levels.length()").value(4))
			.andExpect(jsonPath("$.levels[0].level").value(1))
			.andExpect(jsonPath("$.levels[0].designations[0]").value("Waiter / Waitress"))
			.andExpect(jsonPath("$.levels[3].level").value(4))
			.andExpect(jsonPath("$.levels[3].designations[0]").value("Branch Manager"));
	}

	@Test
	void anUnknownBranchIsNotFound() throws Exception {
		read(this.tenant, UUID.randomUUID()).andExpect(status().isNotFound());
	}

}
