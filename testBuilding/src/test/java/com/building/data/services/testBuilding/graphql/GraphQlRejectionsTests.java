package com.building.data.services.testBuilding.graphql;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class GraphQlRejectionsTests {

	private final MockHttpServletResponse response = new MockHttpServletResponse();

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
			``               | Request body is empty
			`  `             | Request body is empty
			{                | Request body is not a JSON object
			[]               | Request body is not a JSON object
			{"query":"a"} x  | Request body is not a JSON object
			{}               | Request body has no \\"query\\" string
			{"query":{}}     | Request body has no \\"query\\" string
			""")
	void saysWhyABadRequestWasRefused(String body, String message) throws Exception {
		refusedWith(400, "POST", "application/json", body);

		assertThat(this.response.getStatus()).isEqualTo(400);
		assertThat(this.response.getContentAsString()).contains("\"message\":\"" + message + "\"");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
			405 | GET  | application/json                  | Use POST for /graphql
			415 | POST | text/plain                        | Content-Type must be application/json
			415 | POST | bad                               | Content-Type must be application/json
			""")
	void saysWhyTheMethodOrTypeWasRefused(int status, String method, String type, String message) throws Exception {
		refusedWith(status, method, type, "{\"query\":\"a\"}");

		assertThat(this.response.getStatus()).isEqualTo(status);
		assertThat(this.response.getContentAsString()).contains(message);
	}

	/** Refused for something else, so the refusal is passed on as it was. */
	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
			400 | POST | application/json                  | {"query":"a","variables":5}
			415 | POST | application/json                  | {"query":"a"}
			415 | POST | application/json;charset=nonsense | {"query":"a"}
			404 | PUT  | application/json                  | {}
			""")
	void leavesOtherRefusalsAsTheyAre(int status, String method, String type, String body) throws Exception {
		refusedWith(status, method, type, body);

		assertThat(this.response.getStatus()).isEqualTo(status);
		assertThat(this.response.getContentAsString()).isEmpty();
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
			{"query":5}    | null
			{"query":true} | null
			""")
	void refusesAQueryThatIsANumberOrABoolean(String body, String ignored) throws Exception {
		boolean[] reached = new boolean[1];

		GraphQlRejections.handle(request("POST", "application/json"), this.response,
				body.getBytes(StandardCharsets.UTF_8), held -> reached[0] = true);

		assertThat(reached[0]).isFalse();
		assertThat(this.response.getStatus()).isEqualTo(400);
		assertThat(this.response.getContentAsString()).contains("has no \\\"query\\\" string");
	}

	@Test
	void leavesANumericQueryOfAnotherContentTypeToSpring() throws Exception {
		refusedWith(415, "POST", "text/plain", "{\"query\":5}");

		assertThat(this.response.getStatus()).isEqualTo(415);
	}

	@Test
	void leavesANumericQueryWithAnUnknownCharsetToSpring() throws Exception {
		refusedWith(415, "POST", "application/json;charset=nonsense", "{\"query\":5}");

		assertThat(this.response.getStatus()).isEqualTo(415);
		assertThat(this.response.getContentAsString()).isEmpty();
	}

	/** For example a timeout, which comes after the filter has returned. */
	@Test
	void passesOnAnErrorOfAnAsynchronousAnswer() throws Exception {
		MockHttpServletRequest request = request("POST", "application/json");
		request.setAsyncSupported(true);
		HttpServletResponse[] later = new HttpServletResponse[1];

		GraphQlRejections.handle(request, this.response, "{\"query\":\"a\"}".getBytes(StandardCharsets.UTF_8), held -> {
			request.startAsync(request, held);
			later[0] = held;
		});
		later[0].sendError(503);

		assertThat(this.response.getStatus()).isEqualTo(503);
	}

	@Test
	void leavesASuccessfulResponseAlone() throws Exception {
		GraphQlRejections.handle(request("POST", "application/json"), this.response,
				"{\"query\":\"a\"}".getBytes(StandardCharsets.UTF_8), held -> held.getWriter().write("ok"));

		assertThat(this.response.getStatus()).isEqualTo(200);
		assertThat(this.response.getContentAsString()).isEqualTo("ok");
	}

	private void refusedWith(int status, String method, String type, String body)
			throws ServletException, IOException {
		GraphQlRejections.handle(request(method, type), this.response, body.getBytes(StandardCharsets.UTF_8),
				held -> held.sendError(status));
	}

	private static MockHttpServletRequest request(String method, String type) {
		MockHttpServletRequest request = new MockHttpServletRequest(method, "/graphql");
		request.addHeader("Content-Type", type);
		return request;
	}

}
