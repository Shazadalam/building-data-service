package com.building.data.services.testBuilding.access;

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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The messages of spec 011, as a client of the running app sees them. */
class RejectionMessageTests {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final String KEY = "acceptance-key-7Qx2";

    private static final String KEY_HEADER = "X-API-Key";

    private static final String MISSING = "Missing X-API-Key header";

    private static final String INVALID = "Invalid API key in X-API-Key header";

    private static final String BEARER =
            "Bearer tokens are not supported; send the API key in the X-API-Key header";

    private static final String ORIGIN =
            "Origin not allowed; only localhost, 127.0.0.1 and [::1] may call /mcp";

    private static final String TOO_LARGE = "Request body is larger than 10240 bytes";

    private static final String QUERY = "{\"query\":\"{ elements { id } }\"}";

    private static final HttpClient HTTP = HttpClient.newHttpClient();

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

    /** Headers are name and value pairs. */
    private static HttpResponse<String> send(String method, String path, String body, String... headers)
            throws IOException, InterruptedException {
        String port = app.getEnvironment().getProperty("local.server.port");
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        for (int i = 0; i < headers.length; i += 2) {
            request.header(headers[i], headers[i + 1]);
        }
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static void assertRejected(HttpResponse<String> reply, int status, String error, String path,
            String message) {
        assertThat(reply.statusCode()).isEqualTo(status);
        assertThat(reply.headers().firstValue("Content-Type")).contains("application/json");
        JsonNode body = JSON.readTree(reply.body());
        assertThat(body.path("status").asInt()).isEqualTo(status);
        assertThat(body.path("error").asString()).isEqualTo(error);
        assertThat(body.path("path").asString()).isEqualTo(path);
        assertThat(body.path("message").asString()).isEqualTo(message);
        assertThat(body.has("trace")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/graphql", "/mcp"})
    void missingKey(String path) throws Exception {
        assertRejected(send("POST", path, QUERY), 401, "Unauthorized", path, MISSING);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/graphql", "/mcp"})
    void wrongKey(String path) throws Exception {
        HttpResponse<String> reply = send("POST", path, QUERY, KEY_HEADER, "guess-4471");

        assertRejected(reply, 401, "Unauthorized", path, INVALID);
        assertThat(reply.body()).doesNotContain("guess-4471", KEY);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Bearer token-9912", "bearer token-9912"})
    void bearerToken(String authorization) throws Exception {
        HttpResponse<String> reply = send("POST", "/graphql", QUERY, "Authorization", authorization);

        assertRejected(reply, 401, "Unauthorized", "/graphql", BEARER);
        assertThat(reply.body()).doesNotContain("token-9912");
    }

    @Test
    void wrongKeyWinsOverBearerToken() throws Exception {
        assertRejected(send("POST", "/graphql", QUERY, KEY_HEADER, "guess", "Authorization", "Bearer x"),
                401, "Unauthorized", "/graphql", INVALID);
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "OPTIONS"})
    void foreignOrigin(String method) throws Exception {
        HttpResponse<String> reply = send(method, "/mcp", null, KEY_HEADER, KEY,
                "Origin", "http://test.example", "Access-Control-Request-Method", "POST");

        assertRejected(reply, 403, "Forbidden", "/mcp", ORIGIN);
        assertThat(reply.body()).doesNotContain("test.example");
    }

    @Test
    void bodyTooLarge() throws Exception {
        String body = QUERY + " ".repeat(10_241 - QUERY.length());

        assertRejected(send("POST", "/graphql", body, KEY_HEADER, KEY),
                413, "Content Too Large", "/graphql", TOO_LARGE);
    }

    @Test
    void localOriginCanStillReadTheReason() throws Exception {
        HttpResponse<String> reply = send("POST", "/mcp", QUERY, "Origin", "http://localhost:3000");

        assertRejected(reply, 401, "Unauthorized", "/mcp", MISSING);
        assertThat(reply.headers().firstValue("Access-Control-Allow-Origin"))
                .contains("http://localhost:3000");
    }

    @Test
    void theRightKeyIsStillAccepted() throws Exception {
        assertThat(send("POST", "/graphql", QUERY, KEY_HEADER, KEY).statusCode()).isEqualTo(200);
    }
}
