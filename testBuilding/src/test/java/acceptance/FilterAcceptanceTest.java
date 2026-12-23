package acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.building.data.services.testBuilding.TestBuildingApplication;
import java.util.List;
import java.util.function.Predicate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.graphql.ExecutionGraphQlService;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;
import org.springframework.graphql.test.tester.GraphQlTester;

/**
 * Acceptance test for specs/002-filter.md.
 * Human-owned: the agent must make it pass without changing it.
 */
@SpringBootTest(classes = TestBuildingApplication.class)
class FilterAcceptanceTest {

    private static final String QUERY = """
            query Elements($category: Category, $level: String) {
              elements(category: $category, level: $level) { id category level }
            }
            """;

    record Element(String id, String category, String level) {
    }

    @Autowired
    ExecutionGraphQlService graphQlService;

    GraphQlTester tester;

    @BeforeEach
    void setUp() {
        tester = ExecutionGraphQlServiceTester.create(graphQlService);
    }

    private List<Element> query(String category, String level) {
        return tester.document(QUERY)
                .variable("category", category)
                .variable("level", level)
                .execute()
                .path("elements")
                .entityList(Element.class)
                .get();
    }

    private List<Element> expected(Predicate<Element> filter) {
        List<Element> matches = query(null, null).stream().filter(filter).toList();
        assertThat(matches).isNotEmpty();
        return matches;
    }

    @Test
    void noArgumentsReturnsEverything() {
        assertThat(query(null, null)).hasSize(200);
    }

    @Test
    void filtersByCategory() {
        assertThat(query("DOOR", null))
                .containsExactlyElementsOf(expected(e -> e.category().equals("DOOR")));
    }

    @Test
    void filtersByLevel() {
        assertThat(query(null, "Level 2"))
                .containsExactlyElementsOf(expected(e -> e.level().equals("Level 2")));
    }

    @Test
    void combinesBothFilters() {
        assertThat(query("DOOR", "Level 2"))
                .containsExactlyElementsOf(expected(
                        e -> e.category().equals("DOOR") && e.level().equals("Level 2")))
                .extracting(Element::id)
                .contains("door-L2-003");
    }

    @Test
    void unknownLevelReturnsEmptyList() {
        assertThat(query(null, "Level 9")).isEmpty();
        assertThat(query(null, "level 2")).isEmpty();
    }

    @Test
    void unknownCategoryIsAnError() {
        tester.document("{ elements(category: ROOF) { id } }")
                .execute()
                .errors()
                .satisfy(errors -> assertThat(errors).isNotEmpty());
    }
}