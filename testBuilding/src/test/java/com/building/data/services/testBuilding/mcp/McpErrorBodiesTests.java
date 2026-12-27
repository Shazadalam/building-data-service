package com.building.data.services.testBuilding.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import io.modelcontextprotocol.spec.McpError;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.http.HttpStatus;
import org.springframework.http.converter.ByteArrayHttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;
import org.springframework.web.util.ServletRequestPathUtils;

class McpErrorBodiesTests {

	private static final List<HttpMessageConverter<?>> CONVERTERS = List.of(new ByteArrayHttpMessageConverter(),
			new StringHttpMessageConverter(StandardCharsets.UTF_8));

	private final List<String> handled = new ArrayList<>();

	private static ServerRequest post(String body) {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/mcp");
		request.setContentType("application/json");
		request.setContent(body.getBytes(StandardCharsets.UTF_8));
		ServletRequestPathUtils.parseAndCache(request);
		return ServerRequest.create(request, CONVERTERS);
	}

	private static String written(ServerResponse response) throws Exception {
		MockHttpServletResponse servlet = new MockHttpServletResponse();
		response.writeTo(new MockHttpServletRequest(), servlet, () -> CONVERTERS);
		return servlet.getContentAsString(StandardCharsets.UTF_8);
	}

	/** Errors that are not in the table of spec 012 are covered too. */
	@ParameterizedTest
	@CsvSource({
			"400, -32602, Some other problem, Some other problem",
			"404, -32603, Session not found: guess-4471, Session not found",
			"500, -32603, java.lang.IllegalStateException in Secret.java, Internal server error",
			"503, -32603, Max number of sessions reached, Max number of sessions reached" })
	void anyMcpErrorBecomesAJsonRpcError(int status, int code, String thrown, String shown) throws Exception {
		McpError failure = McpError.builder(code).message(thrown).data("internal detail").build();

		ServerResponse response = McpErrorBodies.filter(post("{}"),
				request -> ServerResponse.status(HttpStatus.valueOf(status)).body(failure));

		assertThat(response.statusCode().value()).isEqualTo(status);
		assertThat(written(response)).isEqualTo("{\"jsonrpc\":\"2.0\",\"id\":null,\"error\":{\"code\":" + code
				+ ",\"message\":\"" + shown + "\"}}");
	}

	@Test
	void theHandlerStillGetsTheBody() throws Exception {
		ServerResponse ok = ServerResponse.ok().body("done");

		ServerResponse response = McpErrorBodies.filter(post("{\"id\":\"\u00e9\"}"), request -> {
			// Read as the transport reads it, from the servlet request.
			this.handled.add(new String(request.servletRequest().getInputStream().readAllBytes(),
					StandardCharsets.UTF_8));
			return ok;
		});

		assertThat(this.handled).containsExactly("{\"id\":\"\u00e9\"}");
		assertThat(response).isSameAs(ok);
	}

	@Test
	void aNullBodyNeverReachesTheHandler() throws Exception {
		ServerResponse response = McpErrorBodies.filter(post(" null "), request -> {
			throw new AssertionError("handled");
		});

		assertThat(response.statusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(written(response)).contains("-32600", "Invalid message format");
	}

	private static ServerRequest request(String method, String header, String value, byte[] body) {
		MockHttpServletRequest request = new MockHttpServletRequest(method, "/mcp");
		request.addHeader(header, value);
		request.setContent(body);
		ServletRequestPathUtils.parseAndCache(request);
		return ServerRequest.create(request, CONVERTERS);
	}

	@ParameterizedTest
	@ValueSource(strings = { "abc", ";;;" })
	void anUnreadableAcceptHeaderIsA400(String accept) throws Exception {
		ServerResponse response = McpErrorBodies.filter(request("POST", "Accept", accept, new byte[0]), request -> {
			throw new AssertionError("handled");
		});

		assertThat(response.statusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(written(response)).contains("-32601", "Invalid Accept headers");
	}

	@ParameterizedTest
	@ValueSource(strings = { "garbage", "application/json;charset=bogus" })
	void anUnreadableContentTypeIsLeftToTheTransport(String contentType) throws Exception {
		ServerResponse ok = ServerResponse.ok().build();

		ServerResponse response = McpErrorBodies.filter(
				request("POST", "Content-Type", contentType, "null".getBytes(StandardCharsets.UTF_8)), request -> ok);

		assertThat(response).isSameAs(ok);
	}

	@Test
	void aNullBodyIsReadInItsDeclaredCharset() throws Exception {
		ServerResponse response = McpErrorBodies.filter(request("POST", "Content-Type",
				"application/json;charset=UTF-16", "null".getBytes(StandardCharsets.UTF_16)), request -> {
					throw new AssertionError("handled");
				});

		assertThat(response.statusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
	}

	/** One byte over the limit is kept, so the transport can still tell that it is too large. */
	@Test
	void anOversizedBodyStaysOversized() throws Exception {
		byte[] body = new byte[16 * 1024 * 1024 + 100];
		List<Integer> seen = new ArrayList<>();

		McpErrorBodies.filter(request("POST", "Content-Type", "application/json", body), request -> {
			seen.add(request.servletRequest().getInputStream().readAllBytes().length);
			return ServerResponse.ok().build();
		});

		assertThat(seen).containsExactly(16 * 1024 * 1024 + 1);
	}

	@ParameterizedTest
	@ValueSource(strings = { "GET", "DELETE" })
	void otherMethodsAreNotRead(String method) throws Exception {
		ServerRequest sent = request(method, "Accept", "abc", new byte[0]);
		ServerResponse ok = ServerResponse.ok().build();

		ServerResponse response = McpErrorBodies.filter(sent, request -> {
			assertThat(request).isSameAs(sent);
			return ok;
		});

		assertThat(response).isSameAs(ok);
	}

	@Test
	void otherBeansAreLeftAlone() {
		Object bean = new Object();

		assertThat(new McpErrorBodies().postProcessAfterInitialization(bean, "other")).isSameAs(bean);
	}

}
