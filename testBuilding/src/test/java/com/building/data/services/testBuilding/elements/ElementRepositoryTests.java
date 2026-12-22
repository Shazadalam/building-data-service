package com.building.data.services.testBuilding.elements;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.building.data.services.testBuilding.TestBuildingApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.SpringApplication;
import org.springframework.core.io.ByteArrayResource;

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
			"Level 1"           | "Level 9"           | unknown level 'Level 9'
			"properties":{}     | "properties":{"a":1} | property 'a' must be a string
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
	void invalidJsonIsRejected() {
		assertThatThrownBy(() -> load("[{")).isInstanceOf(RuntimeException.class);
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
