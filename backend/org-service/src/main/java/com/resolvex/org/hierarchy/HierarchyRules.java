package com.resolvex.org.hierarchy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.resolvex.org.hierarchy.HierarchyDto.LevelDto;

/**
 * The rules a hierarchy must follow before it can be saved. They are the same as the "Check and save" list on
 * Configure hierarchy, but only these are trusted. Returns the problems by key, in the order they are found.
 */
final class HierarchyRules {

	private HierarchyRules() {
	}

	/**
	 * @param ordinary the levels the administrator sent, without Branch Manager and Tenant Admin
	 * @param known the names of the designations the company has defined
	 */
	static Map<String, String> check(List<LevelDto> ordinary, Set<String> known) {
		Map<String, String> errors = new LinkedHashMap<>();
		List<Integer> numbers = ordinary.stream().map(LevelDto::level).sorted(Comparator.naturalOrder()).toList();

		if (numbers.isEmpty() || numbers.get(0) != 1) {
			errors.put("levels", "Level 1 must exist and be the lowest level");
		}
		else {
			for (int i = 0; i < numbers.size(); i++) {
				if (numbers.get(i) != i + 1) {
					errors.put("levels", "Levels must run 1 to " + numbers.size() + " with no gaps");
					break;
				}
			}
		}

		Set<String> knownLower = new HashSet<>();
		known.forEach((name) -> knownLower.add(name.toLowerCase(Locale.ROOT)));
		Set<String> placed = new HashSet<>();
		List<LevelDto> highestFirst = new ArrayList<>(ordinary);
		highestFirst.sort(Comparator.comparingInt(LevelDto::level).reversed());
		for (LevelDto level : highestFirst) {
			String key = "level-" + level.level();
			if (level.name() == null || level.name().isBlank()) {
				errors.put(key, "Level " + level.level() + " needs a name");
			}
			else if (level.name().trim().length() > 100) {
				errors.put(key, "The name of level " + level.level() + " is too long");
			}
			else if (level.designations() == null || level.designations().isEmpty()) {
				errors.put(key, "Level " + level.level() + " has no designations — assign one or remove the level");
			}
			if (level.designations() == null) {
				continue;
			}
			for (String designation : level.designations()) {
				String lower = (designation == null) ? "" : designation.trim().toLowerCase(Locale.ROOT);
				if (lower.equals(HierarchyDefaults.BRANCH_MANAGER.toLowerCase(Locale.ROOT))) {
					errors.put("designation-" + designation, "Branch Manager is placed automatically above your levels");
				}
				else if (!knownLower.contains(lower)) {
					errors.put("designation-" + designation, designation + " is not one of your designations");
				}
				else if (!placed.add(lower)) {
					errors.put("designation-" + designation, designation + " is on more than one level");
				}
			}
		}
		return errors;
	}

}
