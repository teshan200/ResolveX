package com.resolvex.ticket.ticket;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Used by the background job, for the tickets of every company. */
public interface SlaEventRepository extends JpaRepository<SlaEvent, Long> {

	/** The oldest event of each ticket, if its turn has come. The later ones wait, so they arrive in order. */
	@Query("""
			SELECT e FROM SlaEvent e
			WHERE e.nextTryAt <= :now AND NOT EXISTS (
			  SELECT 1 FROM SlaEvent earlier WHERE earlier.trackingCode = e.trackingCode AND earlier.id < e.id)
			ORDER BY e.id
			""")
	List<SlaEvent> due(Instant now, Limit limit);

}
