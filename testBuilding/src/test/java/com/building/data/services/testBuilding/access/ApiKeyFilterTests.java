package com.building.data.services.testBuilding.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ApiKeyFilterTests {

	private final MockHttpServletResponse response = new MockHttpServletResponse();

	private final MockFilterChain chain = new MockFilterChain();

	private int status(String key, MockHttpServletRequest request) throws Exception {
		new ApiKeyFilter(key, "/graphql", "/mcp").doFilter(request, this.response, this.chain);
		assertThat(this.chain.getRequest() != null).isEqualTo(this.response.getStatus() == 200);
		return this.response.getStatus();
	}

	private static MockHttpServletRequest request(String path, String sent) {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
		if (sent != null) {
			request.addHeader("X-API-Key", sent);
		}
		return request;
	}

	@ParameterizedTest
	@CsvSource(nullValues = "NONE", textBlock = """
			/graphql, secret, 200
			/mcp, secret, 200
			/graphql, NONE, 401
			/graphql, SECRET, 401
			/graphql, secre, 401
			/graph%71l, NONE, 401
			/mc%70, NONE, 401
			/version, NONE, 200
			/actuator/health, NONE, 200
			""")
	void theKeyIsNeededForGraphQlAndMcp(String path, String sent, int expected) throws Exception {
		assertThat(status("secret", request(path, sent))).isEqualTo(expected);
	}

	@ParameterizedTest
	@CsvSource(nullValues = "NONE", textBlock = """
			NONE, NONE, Missing X-API-Key header
			NONE, Basic abc, Missing X-API-Key header
			NONE, Bearerabc, Missing X-API-Key header
			NONE, Bearer token-9912, Bearer tokens are not supported; send the API key in the X-API-Key header
			NONE, bEARER token-9912, Bearer tokens are not supported; send the API key in the X-API-Key header
			guess-4471, NONE, Invalid API key in X-API-Key header
			guess-4471, Bearer token-9912, Invalid API key in X-API-Key header
			""")
	void theMessageSaysWhy(String sent, String authorization, String message) throws Exception {
		MockHttpServletRequest request = request("/graphql", sent);
		if (authorization != null) {
			request.addHeader("Authorization", authorization);
		}

		assertThat(status("secret", request)).isEqualTo(401);
		assertThat(this.response.getContentAsString()).contains("\"message\":\"" + message + "\"")
				.doesNotContain("guess-4471", "token-9912", "secret");
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "   " })
	void aBlankKeyTurnsTheCheckOff(String key) throws Exception {
		assertThat(status(key, request("/graphql", null))).isEqualTo(200);
	}

	@Test
	void spaceAroundTheConfiguredKeyIsIgnored() throws Exception {
		assertThat(status(" secret ", request("/graphql", "secret"))).isEqualTo(200);
	}

	@Test
	void aPreflightNeedsNoKey() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/mcp");
		request.addHeader("Origin", "http://localhost");
		request.addHeader("Access-Control-Request-Method", "POST");

		assertThat(status("secret", request)).isEqualTo(200);
	}

	@Test
	void anOptionsRequestThatIsNotAPreflightNeedsTheKey() throws Exception {
		assertThat(status("secret", new MockHttpServletRequest("OPTIONS", "/mcp"))).isEqualTo(401);
	}

	@ParameterizedTest
	@ValueSource(strings = { "cl\u00e9-secret", "a\tb", "key\u0001" })
	void aKeyThatNoHeaderCouldMatchStopsStartup(String key) {
		assertThatThrownBy(() -> new ApiKeyFilter(key, "/graphql", "/mcp"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("BUILDING_API_KEY")
				.hasMessageNotContaining(key);
	}

}
