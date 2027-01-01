package com.resolvex.ticket.ticket;

import java.util.Comparator;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.resolvex.ticket.ai.AiServiceClient;
import com.resolvex.ticket.org.BranchHierarchy;
import com.resolvex.ticket.org.OrgServiceClient;
import com.resolvex.ticket.org.Person;

/**
 * Finds who can take a ticket: from the company's own hierarchy and the people of the branch who are available now.
 * It asks other services, so it is never used inside a transaction. Throws a runtime exception when org-service
 * cannot answer.
 */
@Component
class CandidateFinder {

	private static final Logger log = LoggerFactory.getLogger(CandidateFinder.class);

	private final OrgServiceClient org;

	private final AiServiceClient ai;

	CandidateFinder(OrgServiceClient org, AiServiceClient ai) {
		this.org = org;
		this.ai = ai;
	}

	/**
	 * @param candidates null when nobody is available
	 * @param atTheTop whether the branch has no level above at all
	 */
	record Above(Candidates candidates, boolean atTheTop) {
	}

	/** Null when nobody in this role is available. */
	Candidates inRole(Ticket ticket, String designation, int level) {
		List<Person> people = available(ticket, designation);
		return people.isEmpty() ? null : new Candidates(List.of(new Candidates.Role(designation, people)), level);
	}

	/** The nearest level above with someone available. When it has several roles, the most relevant one is chosen. */
	Above above(Ticket ticket, String designation, int level) {
		List<BranchHierarchy.Level> higher = this.org.hierarchy(ticket.getTenantId(), ticket.getBranchId())
			.levels()
			.stream()
			.filter((candidate) -> candidate.level() > level)
			.sorted(Comparator.comparingInt(BranchHierarchy.Level::level))
			.toList();
		for (BranchHierarchy.Level next : higher) {
			List<Candidates.Role> roles = next.designations()
				.stream()
				.map((name) -> new Candidates.Role(name, available(ticket, name)))
				.filter((role) -> !role.people().isEmpty())
				.toList();
			if (!roles.isEmpty()) {
				return new Above(new Candidates(mostRelevant(ticket, designation, level, next.level(), roles),
						next.level()), false);
			}
		}
		return new Above(null, higher.isEmpty());
	}

	/** One role, or all of them when ai-service cannot choose: a late ticket must not wait for it. */
	private List<Candidates.Role> mostRelevant(Ticket ticket, String fromDesignation, int fromLevel, int level,
			List<Candidates.Role> roles) {
		if (roles.size() == 1 || ticket.getDescription().isBlank()) {
			return roles;
		}
		try {
			String chosen = this.ai.chooseNext(ticket.getDescription(), fromDesignation, fromLevel, level,
					roles.stream().map(Candidates.Role::designation).toList());
			List<Candidates.Role> match = roles.stream()
				.filter((role) -> role.designation().equalsIgnoreCase(chosen))
				.toList();
			return match.isEmpty() ? roles : match;
		}
		catch (RuntimeException ex) {
			// Only the kind of failure is logged, never what the customer wrote.
			log.warn("ai-service could not choose a role for ticket {}: {}", ticket.getTrackingCode(),
					ex.getClass().getSimpleName());
			return roles;
		}
	}

	private List<Person> available(Ticket ticket, String designation) {
		return this.org.available(ticket.getTenantId(), ticket.getBranchId(), designation);
	}

}
