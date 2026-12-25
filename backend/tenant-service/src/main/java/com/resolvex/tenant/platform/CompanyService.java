package com.resolvex.tenant.platform;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.tenant.billing.SubscriptionSummaries;
import com.resolvex.tenant.billing.SubscriptionSummary;
import com.resolvex.tenant.common.ApiException;
import com.resolvex.tenant.tenant.Tenant;
import com.resolvex.tenant.tenant.TenantRepository;
import com.resolvex.tenant.tenant.TenantStatus;
import com.resolvex.tenant.user.TenantUser;
import com.resolvex.tenant.user.TenantUserRepository;
import com.resolvex.tenant.user.UserRole;

/**
 * The super admin's view of customer companies. The platform company and deleted companies do not exist
 * here. Every company is read and then filtered in memory, which is fine for the number we have; a list of
 * thousands would need the filtering moved into the query.
 */
@Service
class CompanyService {

	private final TenantRepository tenants;

	private final TenantUserRepository users;

	private final SubscriptionSummaries subscriptions;

	CompanyService(TenantRepository tenants, TenantUserRepository users, SubscriptionSummaries subscriptions) {
		this.tenants = tenants;
		this.users = users;
		this.subscriptions = subscriptions;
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
		Tenant tenant = this.tenants.findById(id)
			.filter((found) -> !found.isPlatform() && found.getStatus() != TenantStatus.DELETED)
			.orElseThrow(() -> ApiException.notFound("Company not found."));
		return views(List.of(tenant)).get(0);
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
			.map((user) -> new CompanyView.Admin(user.getFullName(), user.getEmail()))
			.orElse(null);
		return new CompanyView(tenant.getId(), tenant.getCompanyName(), status(tenant, subscription),
				tenant.getCreatedAt(), members.size(), admin, subscription);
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
