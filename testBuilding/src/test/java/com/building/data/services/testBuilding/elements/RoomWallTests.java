package com.building.data.services.testBuilding.elements;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.core.io.ByteArrayResource;

/** The wallIds of rooms: each bad-data rule, and both directions of the link. */
class RoomWallTests {

	private static String element(String id, String category, String level, String wallIds) {
		return "{\"id\":\"" + id + "\",\"category\":\"" + category + "\",\"name\":\"n\",\"level\":\"" + level + "\","
				+ (wallIds == null ? "" : "\"wallIds\":" + wallIds + ",") + "\"properties\":{}}";
	}

	private static ElementRepository load(String... extra) {
		List<String> elements = new ArrayList<>();
		for (int i = 1; i <= 7; i++) {
			elements.add(element("w" + i, "WALL", "Level 1", null));
		}
		elements.add(element("up", "WALL", "Level 2", null));
		elements.addAll(List.of(extra));
		String json = "[" + String.join(",", elements) + "]";
		return new ElementRepository(new ByteArrayResource(json.getBytes(StandardCharsets.UTF_8)));
	}

	@Test
	void linksRoomsAndWallsBothWaysInLoadOrder() {
		ElementRepository repository = load(element("b", "ROOM", "Level 1", "[\"w2\",\"w1\"]"),
				element("a", "ROOM", "Level 1", "[\"w1\"]"));

		assertThat(repository.findWalls("b")).extracting(Element::id).containsExactly("w1", "w2");
		assertThat(repository.findRooms("w1")).extracting(Element::id).containsExactly("b", "a");
		assertThat(repository.findRooms("w3")).isEmpty();
		assertThat(repository.findWalls("w1")).isEmpty();
	}

	@Test
	void aRoomMayHaveSixWalls() {
		ElementRepository repository = load(
				element("r", "ROOM", "Level 1", "[\"w1\",\"w2\",\"w3\",\"w4\",\"w5\",\"w6\"]"));

		assertThat(repository.findWalls("r")).hasSize(6);
	}

	@ParameterizedTest
	@CsvSource(delimiter = ';', quoteCharacter = '^', nullValues = "NONE", textBlock = """
			ROOM ; NONE ; a room needs at least one wall
			ROOM ; null ; a room needs at least one wall
			ROOM ; [] ; a room needs at least one wall
			ROOM ; ["w1","w2","w3","w4","w5","w6","w7"] ; a room cannot have more than 6 walls
			ROOM ; ["w1","w1"] ; wall 'w1' is repeated
			ROOM ; ["nope"] ; wall 'nope' does not exist
			ROOM ; ["bad"] ; 'bad' is not a wall
			ROOM ; ["up"] ; wall 'up' is on another level
			ROOM ; "w1" ; field 'wallIds' must be an array of strings
			ROOM ; [1] ; field 'wallIds' must be an array of strings
			WALL ; ["w1"] ; a WALL cannot have wallIds
			WALL ; null ; a WALL cannot have wallIds
			ROOM ; [null] ; field 'wallIds' must be an array of strings
			""")
	void badWallIdsStopStartupNamingTheElement(String category, String wallIds, String problem) {
		assertThatThrownBy(() -> load(element("bad", category, "Level 1", wallIds)))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Element bad: " + problem);
	}

	@Test
	void aWallInThreeRoomsStopsStartupNamingTheWall() {
		assertThatThrownBy(() -> load(element("a", "ROOM", "Level 1", "[\"w1\"]"),
				element("b", "ROOM", "Level 1", "[\"w1\"]"), element("c", "ROOM", "Level 1", "[\"w1\"]")))
				.hasMessageContaining("Element w1: a wall cannot bound more than 2 rooms");
	}

}
