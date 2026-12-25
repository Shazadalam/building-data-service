package acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

import com.building.data.services.testBuilding.TestBuildingApplication;
import com.building.data.services.testBuilding.elements.ElementRepository;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Acceptance test for specs/008-graphql-request-size.md.
 * The rules about specs 001 to 007, version and health are checked by the
 * earlier acceptance and unit tests.
 * Human-owned: the agent must make it pass without changing it.
 */
@SpringBootTest(classes = TestBuildingApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RequestSizeAcceptanceTest {

    private static final int LIMIT = 10_240;

    private static final String SMALL = "{\"query\":\"{ elements { id } }\"}";

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @LocalServerPort
    int port;

    @MockitoSpyBean
    ElementRepository repository;

    private HttpResponse<byte[]> send(String path, String body, boolean chunked) throws Exception {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(chunked
                        // A stream of unknown length is sent without Content-Length.
                        ? HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(bytes))
                        : HttpRequest.BodyPublishers.ofByteArray(bytes))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofByteArray());
    }

    private HttpResponse<byte[]> graphql(String body) throws Exception {
        return send("/graphql", body, false);
    }

    private static String text(HttpResponse<byte[]> response) {
        return new String(response.body(), StandardCharsets.UTF_8);
    }

    /** The small query, padded with whitespace to exactly this many bytes. */
    private static String ofSize(int bytes) {
        String body = SMALL.substring(0, SMALL.length() - 1) + " ".repeat(bytes - SMALL.length()) + "}";
        assertThat(body.getBytes(StandardCharsets.UTF_8)).hasSize(bytes);
        return body;
    }

    private void assertServed(HttpResponse<byte[]> response) {
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(text(response)).contains("wall-L1-001").doesNotContain("\"errors\"");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aBodyAtTheLimitIsServed(boolean chunked) throws Exception {
        assertServed(send("/graphql", ofSize(LIMIT), chunked));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aBodyOneByteOverGets413AndFetchesNothing(boolean chunked) throws Exception {
        HttpResponse<byte[]> response = send("/graphql", ofSize(LIMIT + 1), chunked);

        assertThat(response.statusCode()).isEqualTo(413);
        assertThat(text(response)).doesNotContain("wall-L1-001");
        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"query\":\"{ elements { id } } #%s\"}",
            "{\"query\":\"{ elements { id } }\",\"variables\":{\"x\":\"%s\"}}",
            "{\"query\":\"query A { elements { id } }\",\"operationName\":\"%s\"}",
            "{\"query\":\"{ elements { id } }\",\"extensions\":{\"x\":\"%s\"}}"
    })
    void everyPartOfTheBodyCounts(String template) throws Exception {
        assertThat(graphql(template.formatted("x".repeat(LIMIT))).statusCode()).isEqualTo(413);
    }

    @Test
    void theLimitCountsBytesNotCharacters() throws Exception {
        // Under the limit in characters, but each of these is three bytes.
        String body = "{\"query\":\"{ elements { id } } #%s\"}".formatted("\u20ac".repeat(4_000));
        assertThat(body.length()).isLessThan(LIMIT);

        assertThat(graphql(body).statusCode()).isEqualTo(413);
    }

    @Test
    void theServerKeepsServingAfterARejection() throws Exception {
        assertThat(graphql(ofSize(LIMIT * 2)).statusCode()).isEqualTo(413);

        assertServed(graphql(SMALL));
    }

    @Test
    void theFieldLimitStillApplies() throws Exception {
        HttpResponse<byte[]> response = graphql("{\"query\":\"{ elements { %s} }\"}".formatted("id ".repeat(100)));

        assertThat(text(response)).contains("fields which exceeds maximum allowed 100");
    }

    @Test
    void longAliasesWithinTheLimitsGetAResponseUnderFiveMegabytes() throws Exception {
        // The shapes that gave the largest responses: many aliases, as long as will fit.
        assertBounded("{ elements { %s } }", 99);
        assertBounded("{ elements { host { hosted { host { hosted { %s } } } } } }", 90);
        assertBounded("{ elements { hosted { %s } } }", 97);
    }

    private void assertBounded(String shape, int aliases) throws Exception {
        int length = (LIMIT - 200) / aliases - ":name ".length();
        String fields = IntStream.range(0, aliases)
                .mapToObj(i -> ("a" + i + "x".repeat(length)).substring(0, length) + ":name")
                .collect(Collectors.joining(" "));
        String body = "{\"query\":\"" + shape.formatted(fields) + "\"}";
        assertThat(body.length()).isBetween(LIMIT - 1_000, LIMIT);

        HttpResponse<byte[]> response = graphql(body);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(text(response)).doesNotContain("\"errors\"");
        assertThat(response.body().length).isLessThan(5_000_000);
    }

    @Test
    void anAliasOf128CharactersIsAllowed() throws Exception {
        String alias = "x".repeat(128);

        HttpResponse<byte[]> response = graphql("{\"query\":\"{ elements { %s: id } }\"}".formatted(alias));

        assertServed(response);
        assertThat(text(response)).contains(alias);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{ %s: elements { id } }",
            "{ elements { host { properties { %s: name } } } }",
            "{ elements { ...F } } fragment F on Element { properties { %s: name } }"
    })
    void aLongerAliasIsAnErrorAndFetchesNothing(String query) throws Exception {
        HttpResponse<byte[]> response = graphql("{\"query\":\"" + query.formatted("x".repeat(129)) + "\"}");

        assertThat(text(response))
                .contains("alias longer than 128 characters")
                .doesNotContain("wall-L1-001");
        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{ elements { properties { %1$s } } } fragment F on Property { %2$s: name }",
            "{ elements { %3$s } } fragment F on Property { %2$s: name }",
            "{ %4$s } fragment F on Element { %2$s: name }"
    })
    void theLongestAliasInAFragmentStaysUnderFiveMegabytes(String shape) throws Exception {
        String query = shape.formatted("...F ".repeat(97), "x".repeat(128),
                numbered(49, "p%d: properties { ...F }"), numbered(49, "r%d: elements { ...F }"));

        HttpResponse<byte[]> response = graphql("{\"query\":\"" + query + "\"}");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(text(response)).doesNotContain("\"errors\"");
        assertThat(response.body().length).isLessThan(5_000_000);
    }

    private static String numbered(int count, String text) {
        return IntStream.range(0, count).mapToObj(text::formatted).collect(Collectors.joining(" "));
    }

    @Test
    void mcpIsNotLimited() throws Exception {
        String initialize = """
                {"jsonrpc":"2.0","id":1,"method":"initialize","params":{
                "protocolVersion":"2025-06-18","capabilities":{},
                "clientInfo":{"name":"%s","version":"1"}}}""".formatted("x".repeat(LIMIT * 2));

        assertThat(send("/mcp", initialize, false).statusCode()).isEqualTo(200);
    }
}
