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
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.json.JsonMapper;

/**
 * Acceptance test for specs/012-mcp-error-bodies.md.
 * Human-owned: the agent must make it pass without changing it.
 */
class McpErrorAcceptanceTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final String SESSION = "Mcp-Session-Id";

    private static final String BOTH = "application/json, text/event-stream";

    private static final String INITIALIZE = """
            {"jsonrpc":"2.0","id":1,"method":"initialize","params":{
            "protocolVersion":"2025-06-18","capabilities":{},
            "clientInfo":{"name":"acceptance","version":"1"}}}""";

    private static final String INITIALIZED = """
            {"jsonrpc":"2.0","method":"notifications/initialized"}""";

    private static final String LIST = """
            {"jsonrpc":"2.0","id":2,"method":"tools/list"}""";

    private static final String INVALID_ACCEPT =
            "Invalid Accept headers. Expected TEXT_EVENT_STREAM and APPLICATION_JSON";

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private static ConfigurableApplicationContext app;

    private static String session;

    @BeforeAll
    static void start() throws Exception {
        app = new SpringApplicationBuilder(TestBuildingApplication.class)
                .run("--server.port=0", "--building.api-key=");
        session = send(INITIALIZE, BOTH, null).headers().firstValue(SESSION).orElseThrow();
        send(INITIALIZED, BOTH, session);
    }

    @AfterAll
    static void stop() {
        app.close();
    }

    private static HttpResponse<String> send(String body, String accept, String sessionId)
            throws IOException, InterruptedException {
        String port = app.getEnvironment().getProperty("local.server.port");
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/mcp"))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                .header("Accept", accept)
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (sessionId != null) {
            request.header(SESSION, sessionId);
        }
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** The whole body must be the JSON-RPC error: no other field is allowed. */
    private static void assertError(HttpResponse<String> reply, int status, int code, String message) {
        assertThat(reply.statusCode()).isEqualTo(status);
        assertThat(reply.headers().firstValue("Content-Type").orElse("")).startsWith("application/json");
        String expected = "{\"jsonrpc\":\"2.0\",\"id\":null,\"error\":{\"code\":" + code
                + ",\"message\":\"" + message + "\"}}";
        assertThat(JSON.readTree(reply.body())).isEqualTo(JSON.readTree(expected));
    }

    @Test
    void noSession() throws Exception {
        assertError(send(LIST, BOTH, null), 400, -32601, "Session ID missing");
    }

    @Test
    void unknownSession() throws Exception {
        HttpResponse<String> reply = send(LIST, BOTH, "guess-4471");

        assertError(reply, 404, -32603, "Session not found");
        assertThat(reply.body()).doesNotContain("guess-4471");
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/json", "text/event-stream"})
    void incompleteAcceptHeader(String accept) throws Exception {
        assertError(send(LIST, accept, session), 400, -32601, INVALID_ACCEPT);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{", "[]", "{\"a\":1}", "null"})
    void invalidBodyInASession(String body) throws Exception {
        assertError(send(body, BOTH, session), 400, -32600, "Invalid message format");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "null", "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":5}"})
    void invalidBodyWithoutASession(String body) throws Exception {
        assertError(send(body, BOTH, null), 400, -32600, "Invalid message format");
    }

    @Test
    void aValidRequestStillWorks() throws Exception {
        HttpResponse<String> reply = send(LIST, BOTH, session);

        assertThat(reply.statusCode()).isEqualTo(200);
        assertThat(reply.body()).contains("get_element", "list_elements");
    }
}
