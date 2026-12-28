package com.building.data.services.testBuilding;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** The static pages: what they point to exists, and the examples they offer work. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BrowserPagesTests {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final HttpClient http = HttpClient.newHttpClient();

	@LocalServerPort
	int port;

	@Test
	void swaggerUiFilesAreServed() throws Exception {
		List<String> files = Pattern.compile("(?:href|src)=\"(webjars/[^\"]+)\"")
				.matcher(resource("static/swagger-ui.html"))
				.results()
				.map(found -> found.group(1))
				.toList();

		assertThat(files).hasSize(2);
		for (String file : files) {
			assertThat(send("GET", "/" + file, null, null).statusCode()).as(file).isEqualTo(200);
		}
	}

	@Test
	void swaggerUiLoadsTheDescriptionAndSendsWhatMcpAccepts() throws Exception {
		assertThat(resource("static/swagger-ui.html")).contains("url: 'openapi.json'",
				"request.headers['Accept'] = 'application/json, text/event-stream';");
	}

	@Test
	void theDemoPageOfTheSwaggerUiFilesIsHidden() throws Exception {
		assertThat(send("GET", "/webjars/swagger-ui/5.36.0/index.html", null, null).statusCode()).isEqualTo(404);
	}

	@Test
	void theOperationsThatNeedTheKeySaySo() throws Exception {
		JsonNode paths = JSON.readTree(resource("static/openapi.json")).path("paths");

		for (JsonNode operation : List.of(paths.path("/graphql").path("post"), paths.path("/mcp").path("post"),
				paths.path("/mcp").path("delete"))) {
			assertThat(operation.path("security").path(0).has("apiKey")).isTrue();
		}
	}

	@Test
	void everyGraphQlExampleReturnsData() throws Exception {
		List<JsonNode> examples = examples("/graphql");
		assertThat(examples).hasSize(3);
		for (JsonNode example : examples) {
			HttpResponse<String> reply = send("POST", "/graphql", example.toString(), null);

			assertThat(reply.statusCode()).isEqualTo(200);
			assertThat(JSON.readTree(reply.body()).has("errors")).as(reply.body()).isFalse();
			assertThat(reply.body()).contains("\"id\":");
		}
	}

	@Test
	void theMcpExamplesWorkInOrderAndTheSessionCloses() throws Exception {
		List<JsonNode> examples = examples("/mcp");
		assertThat(examples).hasSize(5);
		String session = null;
		for (JsonNode example : examples) {
			HttpResponse<String> reply = send("POST", "/mcp", example.toString(), session);

			assertThat(reply.statusCode()).as(reply.body()).isIn(200, 202);
			assertThat(reply.body()).doesNotContain("\"error\"", "\"isError\":true");
			if (session == null) {
				session = reply.headers().firstValue("Mcp-Session-Id").orElseThrow();
			}
		}
		assertThat(send("DELETE", "/mcp", null, session).statusCode()).isEqualTo(200);
	}

	private List<JsonNode> examples(String path) throws IOException {
		JsonNode examples = JSON.readTree(resource("static/openapi.json"))
				.path("paths").path(path).path("post").path("requestBody").path("content")
				.path("application/json").path("examples");
		List<JsonNode> values = new ArrayList<>();
		examples.values().forEach(example -> values.add(example.path("value")));
		assertThat(values).isNotEmpty();
		return values;
	}

	private HttpResponse<String> send(String method, String path, String body, String session)
			throws IOException, InterruptedException {
		HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + this.port + path))
				.header("Content-Type", "application/json")
				.header("Accept", "application/json, text/event-stream")
				.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
						: HttpRequest.BodyPublishers.ofString(body));
		if (session != null) {
			request.header("Mcp-Session-Id", session);
		}
		return this.http.send(request.build(), HttpResponse.BodyHandlers.ofString());
	}

	private static String resource(String name) throws IOException {
		try (InputStream in = new ClassPathResource(name).getInputStream()) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

}
