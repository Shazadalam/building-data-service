package com.building.data.services.testBuilding.elements;

import java.util.List;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/** Read-only MCP tools over the same elements as the GraphQL API. */
@Component
public class ElementTools {

	private final ElementRepository repository;

	public ElementTools(ElementRepository repository) {
		this.repository = repository;
	}

	@McpTool(name = "list_elements",
			description = "List building elements, optionally filtered by category, level or both. "
					+ "With no arguments, returns every element.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false,
					idempotentHint = true, openWorldHint = false))
	public List<ElementView> listElements(
			@McpToolParam(required = false, description = "One of WALL, DOOR, WINDOW or ROOM") Category category,
			@McpToolParam(required = false, description = "One of 'Level 1', 'Level 2' or 'Level 3'") String level) {
		return repository.findAll(category, level).stream().map(this::view).toList();
	}

	@McpTool(name = "get_element",
			description = "Get one building element by id. For a door or window, hostId is the wall it sits in; "
					+ "for a wall, hostedIds lists its doors and windows and roomIds the rooms it bounds; "
					+ "for a room, wallIds lists its walls.",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false,
					idempotentHint = true, openWorldHint = false))
	public ElementView getElement(@McpToolParam(description = "Element id, for example door-L2-003") String id) {
		return repository.findById(id)
				.map(this::view)
				.orElseThrow(() -> new IllegalArgumentException("No element with id '" + id + "'"));
	}

	private ElementView view(Element element) {
		return new ElementView(element.id(), element.category(), element.name(), element.level(), element.properties(),
				element.hostId(), ids(repository.findHosted(element.id())), ids(repository.findWalls(element.id())),
				ids(repository.findRooms(element.id())));
	}

	private static List<String> ids(List<Element> elements) {
		return elements.stream().map(Element::id).toList();
	}

}
