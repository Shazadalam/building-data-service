package com.building.data.services.testBuilding.elements;

import java.util.List;

/** An element as the MCP tools return it, with links as ids. */
public record ElementView(String id, Category category, String name, String level, List<Property> properties,
		String hostId, List<String> hostedIds, List<String> wallIds, List<String> roomIds) {
}
