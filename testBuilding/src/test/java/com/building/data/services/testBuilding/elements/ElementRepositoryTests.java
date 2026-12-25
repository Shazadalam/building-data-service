package com.building.data.services.testBuilding.elements;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.building.data.services.testBuilding.TestBuildingApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.SpringApplication;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ElementRepositoryTests {

	private static final String VALID = """
			{"id":"wall-1","category":"WALL","name":"Wall","level":"Level 1","properties":{}}""";

	private static ElementRepository load(String json) {
		return new ElementRepository(new ByteArrayResource(json.getBytes(StandardCharsets.UTF_8)));
	}

	@Test
	void loadsValidElementAndSortsProperties() {
		ElementRepository repository = load("[" + VALID.replace("{}", "{\"b\":\"2\",\"a\":\"1\"}") + "]");

		assertThat(repository.findById("wall-1")).get()
				.satisfies(e -> assertThat(e.properties())
						.containsExactly(new Property("a", "1"), new Property("b", "2")));
		assertThat(repository.findById("nope")).isEmpty();
	}

	@Test
	void filtersByCategoryAndLevelKeepingLoadOrder() {
		ElementRepository repository = load("[" + String.join(",",
				VALID.replace("wall-1", "b"),
				VALID.replace("wall-1", "a").replace("Level 1", "Level 2"),
				VALID.replace("wall-1", "c").replace("\"WALL\"", "\"DOOR\",\"hostId\":\"b\"")) + "]");

		assertThat(repository.findAll(null, null)).extracting(Element::id).containsExactly("b", "a", "c");
		assertThat(repository.findAll(Category.WALL, null)).extracting(Element::id).containsExactly("b", "a");
		assertThat(repository.findAll(null, "Level 1")).extracting(Element::id).containsExactly("b", "c");
		assertThat(repository.findAll(Category.WALL, "Level 1")).extracting(Element::id).containsExactly("b");
		assertThat(repository.findAll(null, "level 1")).isEmpty();
		assertThat(repository.findAll(null, "")).isEmpty();
	}

	private static String element(String id, String category, String level, String hostId) {
		String json = VALID.replace("wall-1", id).replace("WALL", category).replace("Level 1", level);
		return hostId == null ? json : json.replace("{\"id\"", "{\"hostId\":" + hostId + ",\"id\"");
	}

	@Test
	void linksOpeningsToWallsListedLaterInLoadOrder() {
		ElementRepository repository = load("[" + String.join(",",
				element("window-b", "WINDOW", "Level 1", "\"wall-1\""),
				element("door-a", "DOOR", "Level 1", "\"wall-1\""),
				VALID) + "]");

		assertThat(repository.findHosted("wall-1")).extracting(Element::id).containsExactly("window-b", "door-a");
		assertThat(repository.findHosted("door-a")).isEmpty();
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', nullValues = "NONE", textBlock = """
			DOOR   | Level 1 | NONE         | missing field 'hostId'
			WINDOW | Level 1 | NONE         | missing field 'hostId'
			DOOR   | Level 1 | "nope"       | host 'nope' does not exist
			DOOR   | Level 1 | "room-1"     | host 'room-1' is not a wall
			DOOR   | Level 1 | "x"          | host 'x' is not a wall
			DOOR   | Level 2 | "wall-1"     | host 'wall-1' is on another level
			WINDOW | Level 2 | "wall-1"     | host 'wall-1' is on another level
			WALL   | Level 1 | "wall-1"     | a WALL cannot have a hostId
			ROOM   | Level 1 | "wall-1"     | a ROOM cannot have a hostId
			DOOR   | Level 1 | 5            | field 'hostId' must be a string
			""")
	void badHostIsRejectedByName(String category, String level, String hostId, String problem) {
		String json = "[" + String.join(",", VALID, element("room-1", "ROOM", "Level 1", null),
				element("x", category, level, hostId)) + "]";

		assertThatThrownBy(() -> load(json)).hasMessage("Element x: " + problem);
	}

	@Test
	void duplicateIdIsRejected() {
		assertThatThrownBy(() -> load("[" + VALID + "," + VALID + "]"))
				.hasMessage("Element wall-1: duplicate id");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			"category":"WALL",  | ''                  | missing field 'category'
			"name":"Wall",      | ''                  | missing field 'name'
			"level":"Level 1",  | ''                  | missing field 'level'
			,"properties":{}    | ''                  | missing field 'properties'
			"name":"Wall"       | "name":" "          | missing field 'name'
			"WALL"              | "ROOF"              | unknown category 'ROOF'
			"Level 1"           | "Level 4"           | unknown level 'Level 4'
			"name":"Wall"       | "name":5            | field 'name' must be a string
			"properties":{}     | "properties":{"a":1} | property 'a' must be a string
			"properties":{}     | "properties":[]      | field 'properties' must be an object
			""")
	void badElementIsRejectedByName(String target, String replacement, String problem) {
		assertThatThrownBy(() -> load("[" + VALID.replace(target, replacement) + "]"))
				.hasMessage("Element wall-1: " + problem);
	}

	@Test
	void elementWithoutIdIsNamedByPosition() {
		assertThatThrownBy(() -> load("[" + VALID + "," + VALID.replace("\"id\":\"wall-1\",", "") + "]"))
				.hasMessage("Element at index 1: missing field 'id'");
	}

	@Test
	void rootThatIsNotAnArrayIsRejected() {
		assertThatThrownBy(() -> load("{}")).hasMessageStartingWith("Elements file must contain a JSON array");
	}

	@Test
	void invalidJsonIsRejected() {
		assertThatThrownBy(() -> load("[{")).hasMessageStartingWith("Cannot read elements from ");
	}

	@Test
	void repeatedKeyIsRejected() {
		assertThatThrownBy(() -> load("[" + VALID.replace("{}", "{\"a\":\"1\",\"a\":\"2\"}") + "]"))
				.hasMessageStartingWith("Cannot read elements from ")
				.hasMessageContaining("Duplicate");
	}

	@Test
	void shippedDataCoversAllLevelsAndTheRoomFromTheSpec() {
		ElementRepository repository = new ElementRepository(new ClassPathResource("data/elements.json"));

		assertThat(repository.findAll(null, null)).extracting(Element::level).contains("Level 1", "Level 2", "Level 3");
		assertThat(repository.findById("room-L3-010")).contains(new Element("room-L3-010", Category.ROOM,
				"Meeting Room 3.10", "Level 3", List.of(new Property("area_m2", "24.5")), null,
				List.of("wall-L3-001", "wall-L3-002", "wall-L3-003", "wall-L3-004")));
	}

	@Test
	void badDataStopsApplicationStartup(@TempDir Path dir) throws Exception {
		Path file = Files.writeString(dir.resolve("bad.json"), "[" + VALID + "," + VALID + "]");

		assertThatThrownBy(() -> SpringApplication
				.run(TestBuildingApplication.class, "--server.port=0", "--elements.location=" + file.toUri())
				.close())
				.rootCause()
				.hasMessage("Element wall-1: duplicate id");
	}

}
