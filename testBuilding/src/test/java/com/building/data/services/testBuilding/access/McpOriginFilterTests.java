package com.building.data.services.testBuilding.access;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class McpOriginFilterTests {

	@ParameterizedTest
	@CsvSource(nullValues = "NONE", textBlock = """
			/mcp, NONE, 200
			/mcp, http://localhost:3000, 200
			/mcp, https://[::1], 200
			/mcp, http://test.example, 403
			/mc%70, http://test.example, 403
			/mcp, null, 403
			/mcp, '', 403
			/mcp, http://localhost:99999999999, 403
			/graphql, http://test.example, 200
			""")
	void onlyLocalOriginsReachMcp(String path, String origin, int expected) throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
		if (origin != null) {
			request.addHeader("Origin", origin);
		}
		MockHttpServletResponse response = new MockHttpServletResponse();
		MockFilterChain chain = new MockFilterChain();

		new McpOriginFilter("/mcp").doFilter(request, response, chain);

		assertThat(response.getStatus()).isEqualTo(expected);
		assertThat(chain.getRequest() != null).isEqualTo(expected == 200);
		if (expected == 403) {
			assertThat(response.getContentAsString()).contains(
					"\"message\":\"Origin not allowed; only localhost, 127.0.0.1 and [::1] may call /mcp\"");
		}
	}

}
