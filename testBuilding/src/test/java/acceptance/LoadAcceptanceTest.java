package acceptance;

import com.building.data.services.testBuilding.TestBuildingApplication;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.graphql.ExecutionGraphQlService;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;
import org.springframework.graphql.test.tester.GraphQlTester;

/**
 * Acceptance test for specs/001-load.md.
 * Human-owned: the agent must make it pass without changing it.
 */
@SpringBootTest(classes = TestBuildingApplication.class)
class LoadAcceptanceTest {

    private static final String ELEMENT_QUERY = """
            query Element($id: ID!) {
              element(id: $id) {
                id
                category
                name
                level
                properties { name value }
              }
            }
            """;

    record Property(String name, String value) {
    }

    record Element(String id, String category, String name, String level, List<Property> properties) {
    }

    @Autowired
    ExecutionGraphQlService graphQlService;

    GraphQlTester tester;

    @BeforeEach
    void setUp() {
        tester = ExecutionGraphQlServiceTester.create(graphQlService);
    }

    // Check 1: exactly 200 elements are loaded.
    @Test
    void loadsExactly200Elements() {
        tester.document("{ elements { id } }")
                .execute()
                .path("elements[*].id")
                .entityList(String.class)
                .hasSize(200);
    }

    // Check 2: the door matches the table, and width_mm is its only property.
    @Test
    void fetchesDoorById() {
        Element expected = new Element(
                "door-L2-003", "DOOR", "Single Flush Door 900", "Level 2",
                List.of(new Property("width_mm", "900")));

        tester.document(ELEMENT_QUERY)
                .variable("id", "door-L2-003")
                .execute()
                .path("element")
                .entity(Element.class)
                .isEqualTo(expected);
    }

    // Check 3: properties come back sorted by name.
    @Test
    void returnsPropertiesSortedByName() {
        Element expected = new Element(
                "wall-L1-001", "WALL", "Exterior Wall 200mm", "Level 1",
                List.of(new Property("fireRating", "120 min"),
                        new Property("length_mm", "6000")));

        tester.document(ELEMENT_QUERY)
                .variable("id", "wall-L1-001")
                .execute()
                .path("element")
                .entity(Element.class)
                .isEqualTo(expected);
    }

    // Check 4: an unknown id returns null, not an error.
    @Test
    void returnsNullForUnknownId() {
        tester.document(ELEMENT_QUERY)
                .variable("id", "no-such-id")
                .execute()
                .errors().verify()
                .path("element")
                .valueIsNull();
    }
}