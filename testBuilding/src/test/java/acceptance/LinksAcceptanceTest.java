package acceptance;

import static org.assertj.core.api.Assertions.assertThat;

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
 * Acceptance test for specs/003-links.md.
 * Human-owned: the agent must make it pass without changing it.
 */
@SpringBootTest(classes = TestBuildingApplication.class)
class LinksAcceptanceTest {

    record Ref(String id, String category, String level) {
    }

    record Element(String id, String category, String level, Ref host, List<Ref> hosted) {

        boolean isOpening() {
            return category.equals("DOOR") || category.equals("WINDOW");
        }
    }

    @Autowired
    ExecutionGraphQlService graphQlService;

    List<Element> elements;

    @BeforeEach
    void setUp() {
        GraphQlTester tester = ExecutionGraphQlServiceTester.create(graphQlService);
        elements = tester.document("""
                        { elements {
                            id category level
                            host { id category level }
                            hosted { id category level }
                        } }
                        """)
                .execute()
                .path("elements")
                .entityList(Element.class)
                .get();
        assertThat(elements).hasSize(200);
    }

    private Element byId(String id) {
        return elements.stream().filter(e -> e.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void namedDoorAndWindowHaveTheExpectedHosts() {
        assertThat(byId("door-L2-003").host().id()).isEqualTo("wall-L2-001");
        assertThat(byId("window-L1-001").host().id()).isEqualTo("wall-L1-001");
    }

    @Test
    void everyDoorAndWindowIsHostedByAWallOnItsLevel() {
        assertThat(elements).filteredOn(Element::isOpening).isNotEmpty().allSatisfy(e -> {
            assertThat(e.host()).isNotNull();
            assertThat(e.host().category()).isEqualTo("WALL");
            assertThat(e.host().level()).isEqualTo(e.level());
        });
    }

    @Test
    void wallsAndRoomsHaveNoHost() {
        assertThat(elements).filteredOn(e -> !e.isOpening())
                .allSatisfy(e -> assertThat(e.host()).isNull());
    }

    @Test
    void hostedIsTheReverseOfHost() {
        assertThat(elements).allSatisfy(wall -> assertThat(wall.hosted())
                .extracting(Ref::id)
                .containsExactlyElementsOf(elements.stream()
                        .filter(e -> e.host() != null && e.host().id().equals(wall.id()))
                        .map(Element::id)
                        .toList()));
        assertThat(byId("wall-L2-001").hosted()).extracting(Ref::id).contains("door-L2-003");
    }
}