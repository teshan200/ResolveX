package com.resolvex.org.hierarchy;

import java.util.List;

/** The hierarchy as the web app reads and sends it. Levels are listed from the top (Tenant Admin) down. */
public record HierarchyDto(List<LevelDto> levels, List<String> unused) {

	/** {@code reserved} is true for Branch Manager (n+1) and Tenant Admin (n+2), which are placed automatically. */
	public record LevelDto(int level, String name, boolean reserved, List<String> designations) {
	}

}
