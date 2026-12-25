package acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

import com.building.data.services.testBuilding.TestBuildingApplication;
import com.building.data.services.testBuilding.elements.ElementRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Acceptance test for specs/007-graphql-query-width.md.
 * The rules about specs 001 to 003 and about MCP, version and health are
 * checked by the earlier acceptance and unit tests.
 * Human-owned: the agent must make it pass without changing it.
 */
@SpringBootTest(classes = TestBuildingApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class QueryWidthAcceptanceTest {

    private static final String TOO_WIDE = "fields which exceeds maximum allowed 100";
    private static final String TOO_DEEP = "exceeds maximum allowed depth 6";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    int port;

    @MockitoSpyBean
    ElementRepository repository;

    private JsonNode post(String query) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/graphql"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("query", query))))
                .build();
        return JSON.readTree(http.send(request, HttpResponse.BodyHandlers.ofString()).body());
    }

    private void assertAllowed(String query) throws Exception {
        JsonNode response = post(query);

        assertThat(response.path("errors").isMissingNode()).as(response.path("errors").toString()).isTrue();
        assertThat(response.path("data").isObject()).isTrue();
    }

    private void assertTooWide(String query) throws Exception {
        assertRejected(query, TOO_WIDE);
    }

    private void assertRejected(String query, String message) throws Exception {
        JsonNode response = post(query);

        assertThat(response.path("errors").toString()).contains(message);
        JsonNode data = response.path("data");
        assertThat(data.isMissingNode() || data.isNull()).isTrue();
    }

    /** The text for i from 0 to count - 1, each with i in place of %d. */
    private static String repeat(int count, String text) {
        return IntStream.range(0, count).mapToObj(i -> text.formatted(i)).collect(Collectors.joining(" "));
    }

    @Test
    void aSmallQueryIsAllowed() throws Exception {
        assertAllowed("{ elements { id } }");
    }

    @Test
    void rootAliasesCountEachTime() throws Exception {
        String fifty = repeat(50, "a%d: elements { id }");
        assertAllowed("{ " + fifty + " }");

        // 49 copies of 2, and one of 3.
        assertTooWide("{ " + repeat(49, "a%d: elements { id }") + " b: elements { id level } }");
    }

    @Test
    void nestedAliasesCount() throws Exception {
        assertAllowed("{ elements { " + repeat(99, "a%d: id") + " } }");
        assertTooWide("{ elements { " + repeat(100, "a%d: id") + " } }");
    }

    @Test
    void eachUseOfAFragmentCounts() throws Exception {
        String fragment = " fragment F on Element { id name level }";
        String copies = repeat(25, "a%d: elements { ...F }");

        assertAllowed("{ " + copies + " }" + fragment);
        assertTooWide("{ " + copies + " b: element(id: \"wall-L1-001\") { id } }" + fragment);
    }

    @Test
    void typenameCounts() throws Exception {
        assertAllowed("{ elements { " + repeat(99, "a%d: __typename") + " } }");
        assertTooWide("{ elements { " + repeat(100, "a%d: __typename") + " } }");
    }

    @Test
    void aRejectedQueryFetchesNothing() throws Exception {
        assertTooWide("{ " + repeat(51, "a%d: elements { id }") + " }");

        verifyNoInteractions(repository);
    }

    @Test
    void everyFieldWithHostAndHostedIsAllowed() throws Exception {
        String fields = "id category name level properties { name value }";

        assertAllowed("{ elements { " + fields + " host { " + fields + " } hosted { " + fields + " } } }");
    }

    @Test
    void theSameFieldTwiceCountsTwice() throws Exception {
        assertTooWide("{ elements { " + repeat(100, "id") + " } }");
    }

    @Test
    void theDepthLimitStillApplies() throws Exception {
        assertAllowed("{ elements { host { hosted { host { hosted { id } } } } } }");
        assertRejected("{ elements { host { hosted { host { hosted { host { id } } } } } } }", TOO_DEEP);
    }

    @Test
    void aFragmentUsedHigherUpDoesNotHideDepth() throws Exception {
        String fragment = " fragment F on Element { host { hosted { id } } }";

        assertRejected("{ elements { ...F hosted { host { hosted { host { ...F } } } } } }" + fragment, TOO_DEEP);
    }
}
