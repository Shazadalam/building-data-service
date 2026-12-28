package acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.building.data.services.testBuilding.TestBuildingApplication;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Acceptance test for specs/014-homepage.md.
 * Human-owned: the agent must make it pass without changing it.
 */
class HomepageAcceptanceTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final String KEY = "acceptance-key-7Qx2";

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static ConfigurableApplicationContext app;

    @BeforeAll
    static void start() {
        app = new SpringApplicationBuilder(TestBuildingApplication.class)
                .run("--server.port=0", "--building.api-key=" + KEY);
    }

    @AfterAll
    static void stop() {
        app.close();
    }

    /** Sends no key. */
    private static HttpResponse<String> send(String method, String path, String accept)
            throws IOException, InterruptedException {
        String port = app.getEnvironment().getProperty("local.server.port");
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", accept);
        if (method.equals("POST")) {
            request.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"query\":\"{ elements { id } }\"}"));
        }
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String page(String path) throws Exception {
        HttpResponse<String> reply = send("GET", path, "text/html");
        assertThat(reply.statusCode()).isEqualTo(200);
        assertThat(reply.headers().firstValue("Content-Type").orElse("")).startsWith("text/html");
        assertThat(reply.body()).doesNotContain(KEY);
        return reply.body();
    }

    private static JsonNode description() throws Exception {
        HttpResponse<String> reply = send("GET", "/openapi.json", "application/json");
        assertThat(reply.statusCode()).isEqualTo(200);
        assertThat(reply.body()).doesNotContain(KEY);
        return JSON.readTree(reply.body());
    }

    // 1. Homepage

    @Test
    void theHomepageDescribesTheService() throws Exception {
        String text = page("/").replaceAll("\\s+", " ");

        assertThat(text)
                .contains("building-data-service", "read-only service", "walls, doors, windows")
                .contains("/graphql", "/mcp", "/version", "/actuator/health", "X-API-Key")
                .doesNotContain("Whitelabel");
    }

    @ParameterizedTest
    @ValueSource(strings = {"swagger-ui.html", "graphiql"})
    void theHomepageLinksToTheTools(String target) throws Exception {
        assertThat(page("/")).containsPattern("href=\"/?" + target + "\"");
    }

    // 2 and 3. Swagger UI and GraphiQL

    @Test
    void swaggerUiOpensWithoutAKey() throws Exception {
        assertThat(page("/swagger-ui.html")).containsIgnoringCase("swagger");
    }

    @Test
    void graphiQlOpensWithoutAKey() throws Exception {
        assertThat(page("/graphiql")).containsIgnoringCase("graphiql");
    }

    @ParameterizedTest
    @CsvSource({
            "/version, get",
            "/actuator/health, get",
            "/graphql, post",
            "/mcp, post",
            "/mcp, delete"
    })
    void theDescriptionListsEachOperation(String path, String method) throws Exception {
        JsonNode description = description();

        assertThat(description.path("openapi").asString()).startsWith("3.");
        assertThat(description.path("paths").path(path).has(method)).isTrue();
    }

    @Test
    void theDescriptionSaysHowToSendTheKey() throws Exception {
        assertThat(description().path("components").path("securitySchemes").values())
                .anySatisfy(scheme -> {
                    assertThat(scheme.path("type").asString()).isEqualTo("apiKey");
                    assertThat(scheme.path("in").asString()).isEqualTo("header");
                    assertThat(scheme.path("name").asString()).isEqualTo("X-API-Key");
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"initialize", "notifications/initialized", "tools/list", "list_elements",
            "get_element", "Mcp-Session-Id"})
    void theDescriptionCoversMcp(String word) throws Exception {
        assertThat(description().path("paths").path("/mcp").toString()).contains(word);
    }

    // Rules

    @ParameterizedTest
    @ValueSource(strings = {"/graphql", "/mcp"})
    void theApisStillNeedTheKey(String path) throws Exception {
        assertThat(send("POST", path, "application/json, text/event-stream").statusCode()).isEqualTo(401);
    }

    @Test
    void anUnknownPathIsStillNotFound() throws Exception {
        assertThat(send("GET", "/no-such-page", "text/html").statusCode()).isEqualTo(404);
    }
}
