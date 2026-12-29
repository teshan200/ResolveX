package com.resolvex.tenant.platform;

import java.util.List;
import java.util.Map;

/** {@code counts} covers every company, whatever the search and filter; "ALL" is their total. */
public record CompanyPage(List<CompanyView> companies, int total, int page, int pageCount, Map<String, Integer> counts) {

}
