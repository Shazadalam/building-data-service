package acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.building.data.services.testBuilding.TestBuildingApplication;
import graphql.introspection.IntrospectionQuery;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Acceptance test for specs/010-ready-for-manual-testing.md, sections 1 to 6.
 * Human-owned: the agent must make it pass without changing it.
 */
@ExtendWith(OutputCaptureExtension.class)
class ReadinessAcceptanceTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final String KEY = "acceptance-key-7Qx2";

    private static final String KEY_HEADER = "X-API-Key";

    private static final String SESSION = "Mcp-Session-Id";

    private static final String LOCAL = "http://localhost:3000";

    private static final String EVIL = "http://evil.example";

    private static final String ALLOW_ORIGIN = "Access-Control-Allow-Origin";

    private static final String INITIALIZE = """
            {"jsonrpc":"2.0","id":1,"method":"initialize","params":{
            "protocolVersion":"2025-06-18","capabilities":{},
            "clientInfo":{"name":"acceptance","version":"1"}}}""";

    private static final String INITIALIZED = """
            {"jsonrpc":"2.0","method":"notifications/initialized"}""";

    private static final String CALL = """
            {"jsonrpc":"2.0","id":2,"method":"tools/call",
            "params":{"name":"get_element","arguments":{"id":"door-L2-003"}}}""";

    private static final String ELEMENTS = "{\"query\":\"{ elements { id } }\"}";

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private static ConfigurableApplicationContext keyed;

    private static ConfigurableApplicationContext open;

    @BeforeAll
    static void start() {
        keyed = app(KEY);
        open = app("");
    }

    @AfterAll
    static void stop() {
        keyed.close();
        open.close();
    }

    private static ConfigurableApplicationContext app(String key) {
        return new SpringApplicationBuilder(TestBuildingApplication.class)
                .run("--server.port=0", "--building.api-key=" + key);
    }

    private record Reply(int status, HttpResponse<?> response, String body) {

        String header(String name) {
            return response.headers().firstValue(name).orElse(null);
        }
    }

    /** Headers are name and value pairs. A null value leaves that header out. */
    private static Reply send(ConfigurableApplicationContext app, String method, String path, String body,
            String... headers) throws IOException, InterruptedException {
        String port = app.getEnvironment().getProperty("local.server.port");
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        for (int i = 0; i < headers.length; i += 2) {
            if (headers[i + 1] != null) {
                request.header(headers[i], headers[i + 1]);
            }
        }
        HttpResponse<InputStream> response = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = response.body()) {
            // A served GET /mcp is an open event stream, so only read bodies that end.
            boolean stream = method.equals("GET") && path.equals("/mcp") && response.statusCode() == 200;
            String text = stream ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return new Reply(response.statusCode(), response, text);
        }
    }

    private static String openSession(ConfigurableApplicationContext app, String key)
            throws IOException, InterruptedException {
        String session = send(app, "POST", "/mcp", INITIALIZE, KEY_HEADER, key).header(SESSION);
        assertThat(session).isNotBlank();
        assertThat(send(app, "POST", "/mcp", INITIALIZED, KEY_HEADER, key, SESSION, session).status())
                .isEqualTo(202);
        return session;
    }

    /** Posts a GraphQL request to the app that needs no key. The answer is never a server error. */
    private static JsonNode graphql(String query, String operationName, Map<String, Object> variables)
            throws IOException, InterruptedException {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("query", query);
        if (operationName != null) {
            request.put("operationName", operationName);
        }
        if (variables != null) {
            request.put("variables", variables);
        }
        Reply reply = send(open, "POST", "/graphql", JSON.writeValueAsString(request));
        assertThat(reply.status()).isLessThan(500);
        assertThat(reply.body()).doesNotContain("INTERNAL_ERROR");
        return JSON.readTree(reply.body());
    }

    private static JsonNode graphql(String query) throws IOException, InterruptedException {
        return graphql(query, null, null);
    }

    private static void assertError(JsonNode response, String message) {
        assertThat(response.path("errors").toString()).contains(message);
        assertThat(response.path("data").isMissingNode() || response.path("data").isNull()).isTrue();
    }

    private static List<String> ids(JsonNode elements) {
        List<String> ids = new ArrayList<>();
        elements.forEach(e -> ids.add(e.isString() ? e.stringValue() : e.path("id").stringValue()));
        return ids;
    }

    // 1. API key

    @Test
    void graphQlServesTheRightKey() throws Exception {
        Reply reply = send(keyed, "POST", "/graphql", ELEMENTS, KEY_HEADER, KEY);

        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.body()).contains("wall-L1-001");
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "wrong", "acceptance-key-7Qx", "acceptance-key-7Qx22", "ACCEPTANCE-KEY-7QX2" })
    void aWrongKeyIsRejected(String key) throws Exception {
        for (String path : List.of("/graphql", "/mcp")) {
            Reply reply = send(keyed, "POST", path, path.equals("/mcp") ? INITIALIZE : ELEMENTS, KEY_HEADER, key);

            assertThat(reply.status()).isEqualTo(401);
            assertThat(reply.header(SESSION)).isNull();
            assertThat(reply.body()).doesNotContain("wall-L").doesNotContain(KEY);
        }
    }

    /** The encoded paths are other spellings of the same two endpoints. */
    @ParameterizedTest
    @ValueSource(strings = { "/graphql", "/graph%71l", "/mcp", "/mc%70" })
    void aMissingKeyIsRejected(String path) throws Exception {
        Reply reply = send(keyed, "POST", path, path.startsWith("/mc") ? INITIALIZE : ELEMENTS);

        assertThat(reply.status()).isEqualTo(401);
        assertThat(reply.header(SESSION)).isNull();
        assertThat(reply.body()).doesNotContain("wall-L");
    }

    @Test
    void anExistingSessionStillNeedsTheKey() throws Exception {
        String session = openSession(keyed, KEY);

        Reply call = send(keyed, "POST", "/mcp", CALL, SESSION, session);
        assertThat(call.status()).isEqualTo(401);
        assertThat(call.body()).doesNotContain("wall-L");
        assertThat(send(keyed, "GET", "/mcp", null, SESSION, session).status()).isEqualTo(401);
        assertThat(send(keyed, "DELETE", "/mcp", null, SESSION, session).status()).isEqualTo(401);

        Reply allowed = send(keyed, "POST", "/mcp", CALL, SESSION, session, KEY_HEADER, KEY);
        assertThat(allowed.status()).isEqualTo(200);
        assertThat(allowed.body()).contains("wall-L2-001");
    }

    @Test
    void healthAndVersionNeedNoKey() throws Exception {
        assertThat(send(keyed, "GET", "/actuator/health", null).status()).isEqualTo(200);
        assertThat(send(keyed, "GET", "/version", null).status()).isEqualTo(200);
    }

    @Test
    void aForeignOriginGets403WithOrWithoutTheKey() throws Exception {
        assertThat(send(keyed, "POST", "/mcp", INITIALIZE, "Origin", EVIL).status()).isEqualTo(403);
        assertThat(send(keyed, "POST", "/mcp", INITIALIZE, "Origin", EVIL, KEY_HEADER, KEY).status())
                .isEqualTo(403);
    }

    @Test
    void withNoKeySetNoneIsNeeded() throws Exception {
        assertThat(send(open, "POST", "/graphql", ELEMENTS).status()).isEqualTo(200);
        assertThat(send(open, "POST", "/mcp", INITIALIZE).status()).isEqualTo(200);
    }

    @Test
    void startingWithoutAKeyLogsAWarning(CapturedOutput output) {
        try (ConfigurableApplicationContext app = app("  ")) {
            assertThat(output.getAll().lines())
                    .anyMatch(line -> line.contains("WARN") && line.contains("BUILDING_API_KEY"));
        }
    }

    @Test
    void theKeyIsNeverLogged(CapturedOutput output) throws Exception {
        send(keyed, "POST", "/graphql", ELEMENTS, KEY_HEADER, KEY);
        send(keyed, "POST", "/mcp", INITIALIZE, KEY_HEADER, KEY);
        send(keyed, "POST", "/graphql", ELEMENTS, KEY_HEADER, KEY + "x");

        assertThat(output.getAll()).doesNotContain(KEY);
    }

    // 2. CORS on /mcp

    private static Reply preflight(String path, String origin, String method) throws Exception {
        return send(keyed, "OPTIONS", path, null, "Origin", origin, "Access-Control-Request-Method", method,
                "Access-Control-Request-Headers",
                "content-type, accept, x-api-key, mcp-session-id, mcp-protocol-version, last-event-id");
    }

    @ParameterizedTest
    @ValueSource(strings = { LOCAL, "https://127.0.0.1", "http://[::1]:5173" })
    void aLocalPreflightSucceedsWithoutAKey(String origin) throws Exception {
        for (String method : List.of("GET", "POST", "DELETE")) {
            Reply reply = preflight("/mcp", origin, method);

            assertThat(reply.status()).isBetween(200, 204);
            assertThat(reply.header(ALLOW_ORIGIN)).isEqualTo(origin);
            assertThat(reply.header("Access-Control-Allow-Methods")).contains(method);
            assertThat(reply.header("Access-Control-Allow-Headers").toLowerCase())
                    .contains("content-type", "accept", "x-api-key", "mcp-session-id", "mcp-protocol-version",
                            "last-event-id");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { EVIL, "http://localhost.evil.example", "null" })
    void aForeignPreflightGets403(String origin) throws Exception {
        Reply reply = preflight("/mcp", origin, "POST");

        assertThat(reply.status()).isEqualTo(403);
        assertThat(reply.header(ALLOW_ORIGIN)).isNull();
    }

    @Test
    void responsesToALocalOriginCanBeReadByTheBrowser() throws Exception {
        Reply served = send(keyed, "POST", "/mcp", INITIALIZE, "Origin", LOCAL, KEY_HEADER, KEY);
        assertThat(served.status()).isEqualTo(200);
        assertThat(served.header(ALLOW_ORIGIN)).isEqualTo(LOCAL);
        assertThat(served.header("Access-Control-Expose-Headers")).containsIgnoringCase(SESSION);

        Reply rejected = send(keyed, "POST", "/mcp", INITIALIZE, "Origin", LOCAL);
        assertThat(rejected.status()).isEqualTo(401);
        assertThat(rejected.header(ALLOW_ORIGIN)).isEqualTo(LOCAL);
    }

    @Test
    void otherEndpointsGetNoCorsHeaders() throws Exception {
        assertThat(send(keyed, "GET", "/version", null, "Origin", LOCAL).header(ALLOW_ORIGIN)).isNull();
        assertThat(send(keyed, "POST", "/graphql", ELEMENTS, "Origin", LOCAL, KEY_HEADER, KEY)
                .header(ALLOW_ORIGIN)).isNull();
    }

    // 3. Rooms and walls

    @Test
    void theMeetingRoomHasItsFourWalls() throws Exception {
        JsonNode room = graphql("{ element(id: \"room-L3-010\") { walls { id rooms { id } } rooms { id } } }")
                .path("data").path("element");

        assertThat(ids(room.path("walls")))
                .containsExactly("wall-L3-001", "wall-L3-002", "wall-L3-003", "wall-L3-004");
        assertThat(room.path("rooms").size()).isZero();
        room.path("walls").forEach(wall -> assertThat(ids(wall.path("rooms"))).contains("room-L3-010"));
    }

    @Test
    void roomsAndWallsFollowTheDataRules() throws Exception {
        JsonNode elements = graphql("{ elements { id category level walls { id } rooms { id } } }")
                .path("data").path("elements");
        Map<String, JsonNode> byId = new LinkedHashMap<>();
        elements.forEach(e -> byId.put(e.path("id").stringValue(), e));
        List<String> order = new ArrayList<>(byId.keySet());
        Map<String, List<String>> roomsOfWall = new HashMap<>();

        for (JsonNode element : byId.values()) {
            List<String> walls = ids(element.path("walls"));
            if (!element.path("category").stringValue().equals("ROOM")) {
                assertThat(walls).isEmpty();
                continue;
            }
            assertThat(walls).hasSizeBetween(1, 6).doesNotHaveDuplicates()
                    .isSortedAccordingTo((a, b) -> order.indexOf(a) - order.indexOf(b));
            for (String wall : walls) {
                assertThat(byId.get(wall).path("category").stringValue()).isEqualTo("WALL");
                assertThat(byId.get(wall).path("level")).isEqualTo(element.path("level"));
                roomsOfWall.computeIfAbsent(wall, w -> new ArrayList<>()).add(element.path("id").stringValue());
            }
        }
        for (JsonNode element : byId.values()) {
            List<String> expected = roomsOfWall.getOrDefault(element.path("id").stringValue(), List.of());
            assertThat(expected).hasSizeLessThanOrEqualTo(2);
            assertThat(ids(element.path("rooms"))).isEqualTo(expected);
        }
    }

    @Test
    void theMcpToolsGiveTheSameLinksAsGraphQl() throws Exception {
        JsonNode elements = graphql("{ elements { id walls { id } rooms { id } } }").path("data").path("elements");
        String session = openSession(open, null);

        String body = send(open, "POST", "/mcp", """
                {"jsonrpc":"2.0","id":2,"method":"tools/call",
                "params":{"name":"list_elements","arguments":{}}}""", SESSION, session).body();
        String message = body.lines().filter(line -> line.startsWith("data:")).map(line -> line.substring(5))
                .findFirst().orElse(body);
        JsonNode tools = JSON.readTree(JSON.readTree(message)
                .path("result").path("content").get(0).path("text").stringValue());

        assertThat(tools.size()).isEqualTo(elements.size());
        for (int i = 0; i < elements.size(); i++) {
            assertThat(tools.get(i).path("wallIds").isArray()).isTrue();
            assertThat(tools.get(i).path("roomIds").isArray()).isTrue();
            assertThat(ids(tools.get(i).path("wallIds"))).isEqualTo(ids(elements.get(i).path("walls")));
            assertThat(ids(tools.get(i).path("roomIds"))).isEqualTo(ids(elements.get(i).path("rooms")));
        }
    }

    // 4. Schema introspection

    @Test
    void theStandardIntrospectionQueryIsAllowed() throws Exception {
        JsonNode response = graphql(IntrospectionQuery.INTROSPECTION_QUERY);

        assertThat(response.has("errors")).isFalse();
        assertThat(response.path("data").path("__schema").path("types").toString()).contains("\"Element\"");
    }

    @Test
    void aDeepTypeQueryIsAllowed() throws Exception {
        JsonNode response = graphql(
                "{ __type(name: \"Element\") { fields { type { ofType { ofType { ofType { name } } } } } } }");

        assertThat(response.has("errors")).isFalse();
    }

    @Test
    void introspectionDoesNotExcuseData() throws Exception {
        assertError(graphql("{ __schema { queryType { name } } "
                + "elements { host { hosted { host { hosted { host { id } } } } } } }"),
                "exceeds maximum allowed depth 6");
    }

    @Test
    void introspectionCannotBeRepeated() throws Exception {
        JsonNode response = graphql("{ a: __schema { queryType { name } } b: __schema { queryType { name } } }");

        assertThat(response.has("errors")).isTrue();
    }

    // 5. Errors

    @ParameterizedTest
    @ValueSource(strings = {
            "subscription { elements { id } }",
            "subscription { elements @skip(if: true) { id } }",
            "subscription($v: Boolean = true) { elements @include(if: $v) { id } }",
            "{ elements { id } } subscription S { elements { id } }"
    })
    void aSubscriptionIsNotSupported(String document) throws Exception {
        String operationName = null;
        if (document.startsWith("{")) {
            document = "query Q " + document;
            operationName = "Q";
        }

        assertError(graphql(document, operationName, null), "Subscriptions are not supported");
        assertError(graphql(document, operationName, java.util.Collections.singletonMap("v", null)),
                "Subscriptions are not supported");
    }

    @Test
    void aNullIncludeDeprecatedNamesTheVariable() throws Exception {
        assertError(graphql("query($d: Boolean = false) { __type(name: \"Element\") "
                + "{ fields(includeDeprecated: $d) { name } } }", null,
                java.util.Collections.singletonMap("d", null)), "Variable 'd' must not be null");
    }

    // 6. Logs

    /** Each message reaches a log statement in the MCP library that repeats what was sent. */
    @ParameterizedTest
    @ValueSource(strings = {
            "{\"jsonrpc\":\"2.0\",\"method\":\"x\\nFORGED entry\"}",
            "{\"jsonrpc\":\"2.0\",\"method\":\"x\\rFORGED entry\"}",
            "{\"jsonrpc\":\"2.0\",\"id\":\"x\\nFORGED entry\",\"result\":{}}"
    })
    void callerTextCannotStartALogLine(String message, CapturedOutput output) throws Exception {
        String session = openSession(open, null);

        send(open, "POST", "/mcp", message, SESSION, session);
        Thread.sleep(500);

        assertThat(output.getAll().lines()).noneMatch(line -> line.startsWith("FORGED"));
    }
}
