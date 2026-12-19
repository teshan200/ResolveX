package com.resolvex.feedback.form;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FeedbackFormRepository extends JpaRepository<FeedbackForm, UUID> {

	/** A form of this tenant. Another tenant's form is not found, the same as one that does not exist. */
	Optional<FeedbackForm> findByIdAndTenantId(UUID id, UUID tenantId);

	List<FeedbackForm> findByTenantId(UUID tenantId);

}
