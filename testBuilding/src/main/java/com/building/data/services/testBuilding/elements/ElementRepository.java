package com.building.data.services.testBuilding.elements;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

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

	/** These two bound how large a response that follows rooms and walls can grow. */
	private static final int MAX_WALLS_PER_ROOM = 6;

	private static final int MAX_ROOMS_PER_WALL = 2;

	private final Map<String, Element> byId;

	private final Map<String, List<Element>> hostedByWall;

	private final Map<String, List<Element>> wallsByRoom;

	private final Map<String, List<Element>> roomsByWall;

	public ElementRepository(@Value("${elements.location:classpath:data/elements.json}") Resource source) {
		this.byId = load(source);
		this.hostedByWall = byId.values().stream()
				.filter(e -> e.hostId() != null)
				.collect(Collectors.groupingBy(Element::hostId, Collectors.toUnmodifiableList()));
		// Walked in load order, so both lists of a link come out in that order.
		Map<String, List<Element>> walls = new HashMap<>();
		Map<String, List<Element>> rooms = new HashMap<>();
		byId.values().forEach(wall -> byId.values().stream()
				.filter(room -> room.wallIds() != null && room.wallIds().contains(wall.id()))
				.forEach(room -> {
					walls.computeIfAbsent(room.id(), id -> new ArrayList<>()).add(wall);
					rooms.computeIfAbsent(wall.id(), id -> new ArrayList<>()).add(room);
				}));
		this.wallsByRoom = walls;
		this.roomsByWall = rooms;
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

	/** Doors and windows in the given wall, in load order. */
	public List<Element> findHosted(String wallId) {
		return hostedByWall.getOrDefault(wallId, List.of());
	}

	/** The walls around the given room, in load order. */
	public List<Element> findWalls(String roomId) {
		return Collections.unmodifiableList(wallsByRoom.getOrDefault(roomId, List.of()));
	}

	/** The rooms the given wall bounds, in load order. */
	public List<Element> findRooms(String wallId) {
		return Collections.unmodifiableList(roomsByWall.getOrDefault(wallId, List.of()));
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
		elements.values().forEach(e -> checkHost(e, elements));
		checkWalls(elements);
		return Collections.unmodifiableMap(elements);
	}

	/** Runs after every element is read, so a host may come later in the file. */
	private static void checkHost(Element element, Map<String, Element> elements) {
		String hostId = element.hostId();
		boolean opening = element.category() == Category.DOOR || element.category() == Category.WINDOW;
		String problem = null;
		if (!opening) {
			problem = hostId == null ? null : "a " + element.category() + " cannot have a hostId";
		}
		else if (hostId == null) {
			problem = "missing field 'hostId'";
		}
		else if (!elements.containsKey(hostId)) {
			problem = "host '" + hostId + "' does not exist";
		}
		else if (elements.get(hostId).category() != Category.WALL) {
			problem = "host '" + hostId + "' is not a wall";
		}
		else if (!elements.get(hostId).level().equals(element.level())) {
			problem = "host '" + hostId + "' is on another level";
		}
		if (problem != null) {
			throw new IllegalStateException("Element " + element.id() + ": " + problem);
		}
	}

	private static void checkWalls(Map<String, Element> elements) {
		Map<String, Integer> roomsPerWall = new HashMap<>();
		for (Element element : elements.values()) {
			List<String> ids = element.wallIds();
			if (element.category() != Category.ROOM) {
				if (ids != null) {
					throw bad(element, "a " + element.category() + " cannot have wallIds");
				}
				continue;
			}
			if (ids == null || ids.isEmpty()) {
				throw bad(element, "a room needs at least one wall in 'wallIds'");
			}
			if (ids.size() > MAX_WALLS_PER_ROOM) {
				throw bad(element, "a room cannot have more than " + MAX_WALLS_PER_ROOM + " walls");
			}
			Set<String> seen = new HashSet<>();
			for (String id : ids) {
				Element wall = elements.get(id);
				if (!seen.add(id)) {
					throw bad(element, "wall '" + id + "' is repeated");
				}
				if (wall == null) {
					throw bad(element, "wall '" + id + "' does not exist");
				}
				if (wall.category() != Category.WALL) {
					throw bad(element, "'" + id + "' is not a wall");
				}
				if (!wall.level().equals(element.level())) {
					throw bad(element, "wall '" + id + "' is on another level");
				}
				if (roomsPerWall.merge(id, 1, Integer::sum) > MAX_ROOMS_PER_WALL) {
					throw bad(wall, "a wall cannot bound more than " + MAX_ROOMS_PER_WALL + " rooms");
				}
			}
		}
	}

	private static IllegalStateException bad(Element element, String problem) {
		return new IllegalStateException("Element " + element.id() + ": " + problem);
	}

	/** Null if the element has no such field. */
	private static List<String> wallIds(JsonNode node, String id) {
		JsonNode array = node.get("wallIds");
		if (array == null) {
			return null;
		}
		if (array.isNull()) {
			return List.of();
		}
		if (!array.isArray()) {
			throw new IllegalStateException("Element " + id + ": field 'wallIds' must be an array of strings");
		}
		List<String> ids = new ArrayList<>();
		for (JsonNode value : array) {
			if (!value.isString()) {
				throw new IllegalStateException("Element " + id + ": field 'wallIds' must be an array of strings");
			}
			ids.add(value.stringValue());
		}
		return List.copyOf(ids);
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
		JsonNode host = node.get("hostId");
		String hostId = host == null || host.isNull() ? null : text(node, "hostId", id);
		return new Element(id, Category.valueOf(category), name, level, properties(node, id), hostId,
				wallIds(node, id));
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
