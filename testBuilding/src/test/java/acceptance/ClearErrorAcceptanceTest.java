package acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.building.data.services.testBuilding.TestBuildingApplication;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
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
 * Acceptance test for specs/013-clear-error-texts.md.
 * Human-owned: the agent must make it pass without changing it.
 */
class ClearErrorAcceptanceTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final String KEY = "acceptance-key-7Qx2";

    private static final String KEY_HEADER = "X-API-Key";

    private static final String SESSION = "Mcp-Session-Id";

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private static ConfigurableApplicationContext app;

    private static String session;

    @BeforeAll
    static void start() throws Exception {
        app = new SpringApplicationBuilder(TestBuildingApplication.class)
                .run("--server.port=0", "--building.api-key=" + KEY);
        session = send("POST", "/mcp", "application/json", """
                {"jsonrpc":"2.0","id":1,"method":"initialize","params":{
                "protocolVersion":"2025-06-18","capabilities":{},
                "clientInfo":{"name":"acceptance","version":"1"}}}""", KEY_HEADER, KEY)
                .headers().firstValue(SESSION).orElseThrow();
        send("POST", "/mcp", "application/json", """
                {"jsonrpc":"2.0","method":"notifications/initialized"}""",
                KEY_HEADER, KEY, SESSION, session);
    }

    @AfterAll
    static void stop() {
        app.close();
    }

    /** Headers are name and value pairs. */
    private static HttpResponse<String> send(String method, String path, String contentType, String body,
            String... headers) throws IOException, InterruptedException {
        String port = app.getEnvironment().getProperty("local.server.port");
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", contentType)
                .header("Accept", "application/json, text/event-stream")
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        for (int i = 0; i < headers.length; i += 2) {
            request.header(headers[i], headers[i + 1]);
        }
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static void assertRejected(HttpResponse<String> reply, int status, String message) {
        assertThat(reply.statusCode()).isEqualTo(status);
        assertThat(reply.headers().firstValue("Content-Type").orElse("")).startsWith("application/json");
        JsonNode body = JSON.readTree(reply.body());
        assertThat(body.path("status").asInt()).isEqualTo(status);
        assertThat(body.path("error").asString()).isNotBlank();
        assertThat(body.path("path").asString()).isEqualTo("/graphql");
        assertThat(body.path("message").asString()).isEqualTo(message);
        assertThat(body.has("trace")).isFalse();
    }

    private static HttpResponse<String> graphql(String body) throws Exception {
        return send("POST", "/graphql", "application/json", body, KEY_HEADER, KEY);
    }

    // 1. /graphql requests

    @Test
    void emptyBody() throws Exception {
        assertRejected(graphql(""), 400, "Request body is empty");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "{\"query\": ", "[]", "5", "\"text\"", "null"})
    void bodyThatIsNotAJsonObject(String body) throws Exception {
        assertRejected(graphql(body), 400, "Request body is not a JSON object");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"q\":\"x\"}", "{\"query\":null}", "{\"query\":5}"})
    void objectWithoutAQueryString(String body) throws Exception {
        assertRejected(graphql(body), 400, "Request body has no \"query\" string");
    }

    @Test
    void wrongMethod() throws Exception {
        assertRejected(send("GET", "/graphql", "application/json", null, KEY_HEADER, KEY),
                405, "Use POST for /graphql");
    }

    @Test
    void wrongContentType() throws Exception {
        assertRejected(send("POST", "/graphql", "text/plain", "{ elements { id } }", KEY_HEADER, KEY),
                415, "Content-Type must be application/json");
    }

    @Test
    void theKeyIsCheckedFirst() throws Exception {
        assertRejected(send("POST", "/graphql", "application/json", ""), 401, "Missing X-API-Key header");
    }

    // 2. GraphQL query errors

    private static JsonNode query(String query, Map<String, Object> variables) throws Exception {
        HttpResponse<String> reply = graphql(JSON.writeValueAsString(Map.of("query", query, "variables", variables)));
        assertThat(reply.statusCode()).isEqualTo(200);
        return JSON.readTree(reply.body());
    }

    private static String onlyMessage(JsonNode response) {
        assertThat(response.path("errors").size()).isEqualTo(1);
        assertThat(response.path("errors").path(0).path("locations").size()).isPositive();
        assertThat(response.path("data").isMissingNode() || response.path("data").isNull()).isTrue();
        return response.path("errors").path(0).path("message").asString();
    }

    @Test
    void unknownCategoryInTheQuery() throws Exception {
        assertThat(onlyMessage(query("{ elements(category: ROOF) { id } }", Map.of())))
                .isEqualTo("'ROOF' is not a category. Use WALL, DOOR, WINDOW or ROOM.");
    }

    @Test
    void unknownCategoryInAVariable() throws Exception {
        assertThat(onlyMessage(query("query($c: Category) { elements(category: $c) { id } }", Map.of("c", "ROOF"))))
                .isEqualTo("'ROOF' is not a category. Use WALL, DOOR, WINDOW or ROOM.");
    }

    @Test
    void categoryInQuotes() throws Exception {
        assertThat(onlyMessage(query("{ elements(category: \"WALL\") { id } }", Map.of())))
                .isEqualTo("Write the category without quotes: WALL, DOOR, WINDOW or ROOM.");
    }

    @Test
    void requiredVariableLeftOut() throws Exception {
        assertThat(onlyMessage(query("query($i: ID!) { element(id: $i) { id } }", Map.of())))
                .isEqualTo("Variable 'i' was not provided");
    }

    @Test
    void requiredVariableSentAsNullKeepsItsMessage() throws Exception {
        Map<String, Object> variables = new java.util.HashMap<>();
        variables.put("i", null);

        assertThat(onlyMessage(query("query($i: ID!) { element(id: $i) { id } }", variables)))
                .contains("for NonNull type 'ID!'");
    }

    // 3. MCP tool errors

    private static JsonNode call(String tool, String arguments) throws Exception {
        HttpResponse<String> reply = send("POST", "/mcp", "application/json",
                "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{\"name\":\"" + tool
                        + "\",\"arguments\":" + arguments + "}}",
                KEY_HEADER, KEY, SESSION, session);
        assertThat(reply.statusCode()).isEqualTo(200);
        String json = reply.body().lines().filter(line -> line.startsWith("data:"))
                .map(line -> line.substring("data:".length())).findFirst().orElse(reply.body());
        return JSON.readTree(json);
    }

    private static String toolError(String tool, String arguments) throws Exception {
        JsonNode result = call(tool, arguments).path("result");
        assertThat(result.path("isError").asBoolean()).isTrue();
        assertThat(result.path("content").size()).isEqualTo(1);
        assertThat(result.has("structuredContent")).isFalse();
        return result.path("content").path(0).path("text").asString();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            get_element   | {"id":"nope"}              | No element with id 'nope'
            get_element   | {}                         | Missing argument 'id'
            get_element   | {"id":null}                | Missing argument 'id'
            get_element   | {"id":5}                   | Argument 'id' must be a string
            list_elements | {"categry":"ROOM"}         | Unknown argument 'categry'
            list_elements | {"level":3}                | Argument 'level' must be a string
            list_elements | {"category":"ROOF"}        | Argument 'category' must be one of WALL, DOOR, WINDOW, ROOM
            list_elements | {"category":3}             | Argument 'category' must be one of WALL, DOOR, WINDOW, ROOM
            """)
    void toolErrorText(String tool, String arguments, String text) throws Exception {
        assertThat(toolError(tool, arguments)).isEqualTo(text);
    }

    @Test
    void severalMistakesAreAllListed() throws Exception {
        assertThat(toolError("get_element", "{\"idd\":\"x\"}").split("; "))
                .containsExactlyInAnyOrderElementsOf(List.of("Missing argument 'id'", "Unknown argument 'idd'"));
    }

    @Test
    void unknownToolIsNamed() throws Exception {
        JsonNode error = call("nope", "{}").path("error");

        assertThat(error.path("code").asInt()).isEqualTo(-32602);
        assertThat(error.path("message").asString()).isEqualTo("Unknown tool: nope");
    }
}
