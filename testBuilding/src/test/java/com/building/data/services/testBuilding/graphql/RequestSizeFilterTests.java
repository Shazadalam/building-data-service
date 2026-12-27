package com.building.data.services.testBuilding.graphql;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class RequestSizeFilterTests {

	private final RequestSizeFilter filter = new RequestSizeFilter("/graphql");

	private final MockHttpServletResponse response = new MockHttpServletResponse();

	private final MockFilterChain chain = new MockFilterChain();

	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	void bodyAtTheLimitReachesTheNextStepUnchanged(boolean withLength) throws Exception {
		byte[] body = body(10_240);

		filter("/graphql", body, withLength);

		assertThat(this.response.getStatus()).isEqualTo(200);
		assertThat(this.chain.getRequest().getInputStream().readAllBytes()).isEqualTo(body);
	}

	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	void bodyOneByteOverIsRejected(boolean withLength) throws Exception {
		filter("/graphql", body(10_241), withLength);

		assertRejected();
	}

	@ParameterizedTest
	@ValueSource(strings = { "/%67raphql", "/graph%71l", "/graphql;a=b" })
	void otherSpellingsOfThePathAreLimited(String path) throws Exception {
		filter(path, body(10_241), true);

		assertRejected();
	}

	@ParameterizedTest
	@ValueSource(strings = { "/mcp", "/version", "/graphql/other", "/graphqlx" })
	void otherPathsAreNotLimited(String path) throws Exception {
		filter(path, body(10_241), true);

		assertThat(this.response.getStatus()).isEqualTo(200);
		assertThat(this.chain.getRequest().getInputStream().readAllBytes()).hasSize(10_241);
	}

	@ParameterizedTest
	@ValueSource(strings = { "/app" })
	void theContextPathIsNotPartOfTheMatch(String contextPath) throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", contextPath + "/graphql");
		request.setContextPath(contextPath);
		request.setContent(body(10_241));

		this.filter.doFilter(request, this.response, this.chain);

		assertRejected();
	}

	@Test
	void theBufferedBodyReportsItsProgress() throws Exception {
		filter("/graphql", body(3), true);
		ServletInputStream stream = this.chain.getRequest().getInputStream();

		assertThat(stream.isReady()).isTrue();
		assertThat(stream.isFinished()).isFalse();
		stream.readAllBytes();
		assertThat(stream.isFinished()).isTrue();
	}

	@Test
	void theBufferedBodyCanBeReadAsText() throws Exception {
		filter("/graphql", "h\u00e9llo".getBytes(StandardCharsets.UTF_8), true);

		assertThat(this.chain.getRequest().getReader().readLine()).isEqualTo("h\u00e9llo");
	}

	@ParameterizedTest
	@ValueSource(strings = { "null", "  null  ", "null\n" })
	void aNullBodyIsABadRequest(String body) throws Exception {
		filter("/graphql", body.getBytes(StandardCharsets.UTF_8), true);

		assertThat(this.response.getStatus()).isEqualTo(400);
		assertThat(this.chain.getRequest()).isNull();
	}

	@Test
	void aNullBodyInAnotherEncodingIsABadRequest() throws Exception {
		filter("/graphql", "null".getBytes(StandardCharsets.UTF_16), true);

		assertThat(this.response.getStatus()).isEqualTo(400);
	}

	@ParameterizedTest
	@ValueSource(strings = { "IBM037", "IBM500", "IBM1047" })
	void aNullBodyIsReadInTheDeclaredCharset(String charset) throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/graphql");
		request.setCharacterEncoding(charset);
		request.setContent("null".getBytes(charset));

		this.filter.doFilter(request, this.response, this.chain);

		assertThat(this.response.getStatus()).isEqualTo(400);
		assertThat(this.chain.getRequest()).isNull();
	}

	@Test
	void anUnknownCharsetIsLeftToGraphQl() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/graphql");
		request.setCharacterEncoding("nonsense");
		request.setContent("{}".getBytes(StandardCharsets.UTF_8));

		this.filter.doFilter(request, this.response, this.chain);

		assertThat(this.chain.getRequest()).isNotNull();
	}

	@Test
	void aNullBodyWithAByteOrderMarkIsABadRequest() throws Exception {
		filter("/graphql", "\ufeffnull".getBytes(StandardCharsets.UTF_8), true);

		assertThat(this.response.getStatus()).isEqualTo(400);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "{}", "\"null\"", "nul", "{\"query\":null}" })
	void otherBodiesAreLeftToGraphQl(String body) throws Exception {
		filter("/graphql", body.getBytes(StandardCharsets.UTF_8), true);

		assertThat(this.chain.getRequest()).isNotNull();
	}

	/** Bytes that differ along the way, so a reordered or repeated chunk would show. */
	private static byte[] body(int size) {
		byte[] body = "0123456789".repeat(size / 10 + 1).getBytes(StandardCharsets.US_ASCII);
		return Arrays.copyOf(body, size);
	}

	private void filter(String path, byte[] body, boolean withLength) throws ServletException, IOException {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", path) {
			@Override
			public int getContentLength() {
				return withLength ? super.getContentLength() : -1;
			}

			@Override
			public long getContentLengthLong() {
				return withLength ? super.getContentLengthLong() : -1;
			}
		};
		request.setContent(body);
		this.filter.doFilter(request, this.response, this.chain);
	}

	private void assertRejected() throws IOException {
		assertThat(this.response.getStatus()).isEqualTo(413);
		assertThat(this.response.getContentAsString())
				.contains("\"message\":\"Request body is larger than 10240 bytes\"");
		assertThat(this.chain.getRequest()).isNull();
	}

}
