package com.resolvex.feedback.form;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FormVersionRepository extends JpaRepository<FormVersion, UUID> {

	/** The draft or the live version of a form (there is at most one of each). */
	Optional<FormVersion> findByFormIdAndState(UUID formId, VersionState state);

	/** The newest version of a form, which decides the next version number. */
	Optional<FormVersion> findFirstByFormIdOrderByNumberDesc(UUID formId);

	List<FormVersion> findByFormIdOrderByNumberDesc(UUID formId);

	/** The current versions of many forms at once, for the forms list. */
	List<FormVersion> findByTenantIdAndFormIdInAndStateIn(UUID tenantId, Collection<UUID> formIds,
			Collection<VersionState> states);

}
