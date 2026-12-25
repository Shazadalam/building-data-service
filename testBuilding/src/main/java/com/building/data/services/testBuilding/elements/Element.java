package com.building.data.services.testBuilding.elements;

import java.util.List;

public record Element(String id, Category category, String name, String level, List<Property> properties,
		String hostId, List<String> wallIds) {
}
