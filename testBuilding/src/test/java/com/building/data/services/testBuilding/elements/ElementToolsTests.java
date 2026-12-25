package com.building.data.services.testBuilding.elements;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ElementToolsTests {

	// The door comes before the window on purpose: hostedIds keeps load order, not id order.
	private static final String JSON = """
			[
			{"id":"wall-a","category":"WALL","name":"Wall A","level":"Level 1","properties":{"b":"2","a":"1"}},
			{"id":"wall-b","category":"WALL","name":"Wall B","level":"Level 2","properties":{}},
			{"id":"z-door","category":"DOOR","name":"Door","level":"Level 1","properties":{},"hostId":"wall-a"},
			{"id":"a-window","category":"WINDOW","name":"Window","level":"Level 1","properties":{},"hostId":"wall-a"}
			]""";

	private final ElementTools tools = new ElementTools(
			new ElementRepository(new ByteArrayResource(JSON.getBytes(StandardCharsets.UTF_8))));

	@Test
	void wallListsItsDoorsAndWindowsInLoadOrder() {
		ElementView wall = tools.getElement("wall-a");

		assertThat(wall.hostedIds()).containsExactly("z-door", "a-window");
		assertThat(wall.hostId()).isNull();
		assertThat(wall.properties()).containsExactly(new Property("a", "1"), new Property("b", "2"));
	}

	@Test
	void everyFieldComesFromTheElement() {
		assertThat(tools.getElement("a-window")).isEqualTo(new ElementView("a-window", Category.WINDOW, "Window",
				"Level 1", List.of(), "wall-a", List.of(), List.of(), List.of()));
	}

	@Test
	void wallWithNoOpeningsHasNoHostedIds() {
		assertThat(tools.getElement("wall-b").hostedIds()).isEmpty();
	}

	@Test
	void openingNamesItsHost() {
		ElementView door = tools.getElement("z-door");

		assertThat(door.hostId()).isEqualTo("wall-a");
		assertThat(door.hostedIds()).isEmpty();
	}

	@Test
	void nullArgumentsMatchEverything() {
		assertThat(tools.listElements(null, null)).extracting(ElementView::id)
				.containsExactly("wall-a", "wall-b", "z-door", "a-window");
		assertThat(tools.listElements(Category.WALL, null)).extracting(ElementView::id)
				.containsExactly("wall-a", "wall-b");
		assertThat(tools.listElements(null, "Level 2")).extracting(ElementView::id).containsExactly("wall-b");
	}

	@Test
	void categoryAndLevelMustBothMatch() {
		assertThat(tools.listElements(Category.WALL, "Level 1")).extracting(ElementView::id)
				.containsExactly("wall-a");
		assertThat(tools.listElements(Category.DOOR, "Level 2")).isEmpty();
	}

	@Test
	void unknownIdIsRejectedWithTheId() {
		assertThatThrownBy(() -> tools.getElement("door-L9-999"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("door-L9-999");
	}

}
