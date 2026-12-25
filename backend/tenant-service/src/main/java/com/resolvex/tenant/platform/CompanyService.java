package com.resolvex.tenant.platform;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.tenant.billing.GracePeriods;
import com.resolvex.tenant.billing.SubscriptionSummaries;
import com.resolvex.tenant.billing.SubscriptionSummary;
import com.resolvex.tenant.common.ApiException;
import com.resolvex.tenant.tenant.Tenant;
import com.resolvex.tenant.tenant.TenantRepository;
import com.resolvex.tenant.tenant.TenantStatus;
import com.resolvex.tenant.user.TenantUser;
import com.resolvex.tenant.user.TenantUserRepository;
import com.resolvex.tenant.user.UserRole;
import com.resolvex.tenant.user.UserStatus;

/**
 * The super admin's view of customer companies. The platform company and deleted companies do not exist
 * here. Every company is read and then filtered in memory, which is fine for the number we have; a list of
 * thousands would need the filtering moved into the query.
 */
@Service
class CompanyService {

	private static final Logger log = LoggerFactory.getLogger(CompanyService.class);

	private final TenantRepository tenants;

	private final TenantUserRepository users;

	private final SubscriptionSummaries subscriptions;

	private final AuditEntryRepository audit;

	private final SuspensionNoticeSender notices;

	private final Clock clock;

	private final GracePeriods gracePeriods;

	CompanyService(TenantRepository tenants, TenantUserRepository users, SubscriptionSummaries subscriptions,
			AuditEntryRepository audit, SuspensionNoticeSender notices, Clock clock,
			GracePeriods gracePeriods) {
		this.tenants = tenants;
		this.users = users;
		this.subscriptions = subscriptions;
		this.audit = audit;
		this.notices = notices;
		this.clock = clock;
		this.gracePeriods = gracePeriods;
	}

	@Transactional(readOnly = true)
	CompanyPage list(String search, CompanyStatus filter, int page, int size) {
		List<CompanyView> all = views(this.tenants.findByPlatformFalseAndStatusNotOrderByCreatedAtDesc(TenantStatus.DELETED));
		String term = search == null ? "" : search.strip().toLowerCase(Locale.ROOT);
		List<CompanyView> matching = all.stream()
			.filter((company) -> filter == null || company.status() == filter)
			.filter((company) -> term.isEmpty() || mentions(company, term))
			.toList();
		List<CompanyView> rows = matching.stream().skip((long) (page - 1) * size).limit(size).toList();
		int pageCount = Math.max(1, (matching.size() + size - 1) / size);
		return new CompanyPage(rows, matching.size(), page, pageCount, counts(all));
	}

	@Transactional(readOnly = true)
	CompanyView get(UUID id) {
		return views(List.of(customer(id))).get(0);
	}

	@Transactional
	CompanyView suspend(UUID id, String actorEmail, String reason) {
		Tenant tenant = customer(id);
		if (tenant.getStatus() != TenantStatus.ACTIVE) {
			throw ApiException.conflict("Only an active company can be suspended.", "status");
		}
		tenant.suspend();
		record(actorEmail, AuditAction.SUSPEND, id, reason, null);
		return views(List.of(tenant)).get(0);
	}

	@Transactional
	CompanyView reactivate(UUID id, String actorEmail, String reason) {
		Tenant tenant = customer(id);
		if (tenant.getStatus() != TenantStatus.SUSPENDED) {
			throw ApiException.conflict("Only a suspended company can be reactivated.", "status");
		}
		tenant.reactivate();
		record(actorEmail, AuditAction.REACTIVATE, id, reason, null);
		return views(List.of(tenant)).get(0);
	}

	@Transactional
	CompanyView extendGrace(UUID id, String actorEmail, int days, String reason) {
		Tenant tenant = customer(id);
		if (views(List.of(tenant)).get(0).status() != CompanyStatus.PAST_DUE) {
			throw ApiException.conflict("Only a company with a failed payment can get more time.", "status");
		}
		int total = this.gracePeriods.extend(id, days);
		record(actorEmail, AuditAction.EXTEND_GRACE, id, reason, days + " days added, " + total + " in total");
		return views(List.of(tenant)).get(0);
	}

	@Transactional
	void delete(UUID id, String actorEmail, String reason) {
		Tenant tenant = customer(id);
		SubscriptionSummary subscription = this.subscriptions.forCompanies(List.of(id)).get(id);
		if (subscription != null && subscription.charging()) {
			throw ApiException.conflict("Cancel the subscription first: PayHere is still charging this company.",
					"subscription");
		}
		tenant.delete();
		record(actorEmail, AuditAction.DELETE, id, reason, null);
	}

	/** Call after the suspension is saved: a mail problem is logged and never undoes it. */
	void notifyAdmins(CompanyView company, String reason) {
		for (TenantUser admin : this.users.findByTenantIdAndRoleAndStatus(company.id(), UserRole.TENANT_ADMIN,
				UserStatus.ACTIVE)) {
			try {
				this.notices.send(admin.getEmail(), admin.getFullName(), company.name(), reason);
			}
			catch (RuntimeException ex) {
				log.error("Could not tell an administrator of company {} about the suspension", company.id(), ex);
			}
		}
	}

	private Tenant customer(UUID id) {
		return this.tenants.findById(id)
			.filter((found) -> !found.isPlatform() && found.getStatus() != TenantStatus.DELETED)
			.orElseThrow(() -> ApiException.notFound("Company not found."));
	}

	private void record(String actorEmail, AuditAction action, UUID companyId, String reason, String details) {
		this.audit.save(new AuditEntry(actorEmail, action, companyId, reason, details, this.clock.instant()));
	}

	private List<CompanyView> views(List<Tenant> companies) {
		List<UUID> ids = companies.stream().map(Tenant::getId).toList();
		Map<UUID, List<TenantUser>> members = this.users.findByTenantIdInOrderByCreatedAt(ids)
			.stream()
			.collect(Collectors.groupingBy(TenantUser::getTenantId));
		Map<UUID, SubscriptionSummary> plans = this.subscriptions.forCompanies(ids);
		return companies.stream()
			.map((tenant) -> view(tenant, members.getOrDefault(tenant.getId(), List.of()), plans.get(tenant.getId())))
			.toList();
	}

	private static CompanyView view(Tenant tenant, List<TenantUser> members, SubscriptionSummary subscription) {
		CompanyView.Admin admin = members.stream()
			.filter((user) -> user.getRole() == UserRole.TENANT_ADMIN)
			.findFirst()
			.map((user) -> new CompanyView.Admin(user.getFullName(), user.getEmail(), user.getLastSeenAt()))
			.orElse(null);
		return new CompanyView(tenant.getId(), tenant.getCompanyName(), status(tenant, subscription),
				tenant.getCreatedAt(), lastActivity(members), members.size(), admin, subscription);
	}

	/** The latest time anyone of the company used ResolveX; null when nobody has since this was recorded. */
	private static Instant lastActivity(List<TenantUser> members) {
		return members.stream()
			.map(TenantUser::getLastSeenAt)
			.filter(Objects::nonNull)
			.max(Comparator.naturalOrder())
			.orElse(null);
	}

	private static CompanyStatus status(Tenant tenant, SubscriptionSummary subscription) {
		if (tenant.getStatus() == TenantStatus.SUSPENDED) {
			return CompanyStatus.SUSPENDED;
		}
		if (tenant.getStatus() == TenantStatus.PENDING) {
			return CompanyStatus.PENDING;
		}
		String billing = subscription == null ? "" : subscription.status();
		return switch (billing) {
			case "PAST_DUE" -> CompanyStatus.PAST_DUE;
			case "TRIALING" -> CompanyStatus.TRIAL;
			default -> CompanyStatus.ACTIVE;
		};
	}

	private static boolean mentions(CompanyView company, String term) {
		String text = company.name() + " "
				+ (company.admin() == null ? "" : company.admin().name() + " " + company.admin().email());
		return text.toLowerCase(Locale.ROOT).contains(term);
	}

	private static Map<String, Integer> counts(List<CompanyView> all) {
		Map<String, Integer> counts = new LinkedHashMap<>();
		counts.put("ALL", all.size());
		for (CompanyStatus status : CompanyStatus.values()) {
			counts.put(status.name(), (int) all.stream().filter((company) -> company.status() == status).count());
		}
		return counts;
	}

}
