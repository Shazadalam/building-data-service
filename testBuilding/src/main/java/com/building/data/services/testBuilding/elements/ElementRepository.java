package com.building.data.services.testBuilding.elements;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Repository;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Elements read once at startup and kept in memory. Bad data fails construction. */
@Repository
public class ElementRepository {

	private static final Set<String> LEVELS = Set.of("Level 1", "Level 2", "Level 3");

	private final Map<String, Element> byId;

	public ElementRepository(@Value("${elements.location:classpath:data/elements.json}") Resource source) {
		this.byId = load(source);
	}

	public List<Element> findAll() {
		return List.copyOf(byId.values());
	}

	/** Elements matching both arguments, in load order. A null argument matches everything. */
	public List<Element> findAll(Category category, String level) {
		return byId.values().stream()
				.filter(e -> category == null || e.category() == category)
				.filter(e -> level == null || e.level().equals(level))
				.toList();
	}

	public Optional<Element> findById(String id) {
		return Optional.ofNullable(byId.get(id));
	}

	private static Map<String, Element> load(Resource source) {
		JsonNode root;
		try (InputStream in = source.getInputStream()) {
			root = JsonMapper.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build().readTree(in);
		}
		catch (IOException e) {
			throw new UncheckedIOException("Cannot read elements from " + source.getDescription(), e);
		}
		catch (JacksonException e) {
			throw new IllegalStateException(
					"Cannot read elements from " + source.getDescription() + ": " + e.getOriginalMessage(), e);
		}
		if (!root.isArray()) {
			throw new IllegalStateException("Elements file must contain a JSON array: " + source.getDescription());
		}
		Map<String, Element> elements = new LinkedHashMap<>();
		for (int i = 0; i < root.size(); i++) {
			Element element = parse(root.get(i), i);
			if (elements.put(element.id(), element) != null) {
				throw new IllegalStateException("Element " + element.id() + ": duplicate id");
			}
		}
		return Collections.unmodifiableMap(elements);
	}

	private static Element parse(JsonNode node, int index) {
		String id = text(node, "id", "at index " + index);
		String category = text(node, "category", id);
		String name = text(node, "name", id);
		String level = text(node, "level", id);
		if (Arrays.stream(Category.values()).noneMatch(c -> c.name().equals(category))) {
			throw new IllegalStateException("Element " + id + ": unknown category '" + category + "'");
		}
		if (!LEVELS.contains(level)) {
			throw new IllegalStateException("Element " + id + ": unknown level '" + level + "'");
		}
		return new Element(id, Category.valueOf(category), name, level, properties(node, id));
	}

	private static String text(JsonNode node, String field, String element) {
		JsonNode value = node.get(field);
		if (value != null && !value.isNull() && !value.isString()) {
			throw new IllegalStateException("Element " + element + ": field '" + field + "' must be a string");
		}
		if (value == null || value.isNull() || value.stringValue().isBlank()) {
			throw new IllegalStateException("Element " + element + ": missing field '" + field + "'");
		}
		return value.stringValue();
	}

	private static List<Property> properties(JsonNode node, String id) {
		JsonNode object = node.get("properties");
		if (object != null && !object.isNull() && !object.isObject()) {
			throw new IllegalStateException("Element " + id + ": field 'properties' must be an object");
		}
		if (object == null || object.isNull()) {
			throw new IllegalStateException("Element " + id + ": missing field 'properties'");
		}
		List<Property> properties = new ArrayList<>();
		for (Map.Entry<String, JsonNode> entry : object.properties()) {
			if (!entry.getValue().isString()) {
				throw new IllegalStateException(
						"Element " + id + ": property '" + entry.getKey() + "' must be a string");
			}
			properties.add(new Property(entry.getKey(), entry.getValue().stringValue()));
		}
		properties.sort(Comparator.comparing(Property::name));
		return List.copyOf(properties);
	}

}
