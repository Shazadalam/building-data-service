package acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.building.data.services.testBuilding.TestBuildingApplication;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * Acceptance test for specs/005-mcp-origin.md.
 * Human-owned: the agent must make it pass without changing it.
 */
@SpringBootTest(classes = TestBuildingApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class McpOriginAcceptanceTest {

    private static final String SESSION = "Mcp-Session-Id";

    private static final String INITIALIZE = """
            {"jsonrpc":"2.0","id":1,"method":"initialize","params":{
            "protocolVersion":"2025-06-18","capabilities":{},
            "clientInfo":{"name":"acceptance","version":"1"}}}""";

    private static final String INITIALIZED = """
            {"jsonrpc":"2.0","method":"notifications/initialized"}""";

    private static final String CALL = """
            {"jsonrpc":"2.0","id":2,"method":"tools/call",
            "params":{"name":"get_element","arguments":{"id":"door-L2-003"}}}""";

    private static final String EVIL = "http://evil.example";

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    int port;

    private record Reply(int status, String session, String body) {
    }

    /** Null origin or session means the header is not sent. */
    private Reply send(String method, String path, String origin, String session, String body)
            throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        if (origin != null) {
            request.header("Origin", origin);
        }
        if (session != null) {
            request.header(SESSION, session);
        }
        HttpResponse<InputStream> response = http.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = response.body()) {
            // A served GET is an open event stream, so only read bodies that end.
            String text = method.equals("GET") ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return new Reply(response.statusCode(), response.headers().firstValue(SESSION).orElse(null), text);
        }
    }

    private Reply initialize(String origin) throws IOException, InterruptedException {
        return send("POST", "/mcp", origin, null, INITIALIZE);
    }

    private String openSession() throws IOException, InterruptedException {
        String session = initialize(null).session();
        assertThat(session).isNotBlank();
        assertThat(send("POST", "/mcp", null, session, INITIALIZED).status()).isEqualTo(202);
        return session;
    }

    @Test
    void aRequestWithNoOriginIsServed() throws Exception {
        Reply reply = initialize(null);

        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.session()).isNotBlank();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://localhost", "http://localhost:3000",
            "https://localhost", "https://localhost:8443",
            "http://127.0.0.1", "http://127.0.0.1:5173",
            "https://127.0.0.1", "https://127.0.0.1:8443",
            "http://[::1]", "http://[::1]:3000",
            "https://[::1]", "https://[::1]:8443"
    })
    void aLocalOriginIsServed(String origin) throws Exception {
        Reply reply = initialize(origin);

        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.session()).isNotBlank();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            EVIL,
            "https://evil.example:443",
            "http://localhost.evil.example",
            "http://127.0.0.1.evil.example",
            "http://evil.example/localhost",
            "http://localhost@evil.example",
            "http://localhost:3000.evil.example",
            "http://192.168.1.10",
            "ftp://localhost",
            "localhost",
            "null",
            ""
    })
    void anyOtherOriginGets403AndNoSession(String origin) throws Exception {
        Reply reply = initialize(origin);

        assertThat(reply.status()).isEqualTo(403);
        assertThat(reply.session()).isNull();
    }

    @Test
    void aForeignOriginCannotUseAnExistingSession() throws Exception {
        String session = openSession();

        Reply call = send("POST", "/mcp", EVIL, session, CALL);
        assertThat(call.status()).isEqualTo(403);
        assertThat(call.body()).doesNotContain("wall-L2-001");

        assertThat(send("GET", "/mcp", EVIL, session, null).status()).isEqualTo(403);
        assertThat(send("DELETE", "/mcp", EVIL, session, null).status()).isEqualTo(403);

        // The session survived the rejected DELETE, and the same call works without the header.
        Reply allowed = send("POST", "/mcp", null, session, CALL);
        assertThat(allowed.status()).isEqualTo(200);
        assertThat(allowed.body()).contains("wall-L2-001");
    }

    @Test
    void otherEndpointsIgnoreTheOrigin() throws Exception {
        assertThat(send("GET", "/version", EVIL, null, null).status()).isEqualTo(200);
        assertThat(send("GET", "/actuator/health", EVIL, null, null).status()).isEqualTo(200);
        assertThat(send("POST", "/graphql", EVIL, null, "{\"query\":\"{ elements { id } }\"}").status())
                .isEqualTo(200);
    }
}
