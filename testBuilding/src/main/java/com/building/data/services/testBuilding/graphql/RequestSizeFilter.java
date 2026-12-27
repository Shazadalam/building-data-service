package com.building.data.services.testBuilding.graphql;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;

import com.building.data.services.testBuilding.access.Rejection;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.RequestPath;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Answers 413 to a GraphQL request body over {@link #MAX_BYTES}. A response repeats each
 * alias once per element, so long aliases in a large request give a huge response.
 * <p>
 * The body is counted as it is read, so a missing or wrong {@code Content-Length} makes
 * no difference.
 * <p>
 * Also answers 400 to a body that is the JSON value {@code null}, which would otherwise
 * end in a server error. It is checked here because the body has already been read.
 */
@Component
class RequestSizeFilter extends OncePerRequestFilter {

	static final int MAX_BYTES = 10_240;

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final PathPattern graphQlPath;

	RequestSizeFilter(@Value("${spring.graphql.http.path:/graphql}") String path) {
		this.graphQlPath = PathPatternParser.defaultInstance.parse(path);
	}

	/** Matches as Spring routes, so encoded spellings of the path are covered. */
	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		RequestPath path = RequestPath.parse(request.getRequestURI(), request.getContextPath());
		return !this.graphQlPath.matches(path.pathWithinApplication());
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		byte[] body = request.getInputStream().readNBytes(MAX_BYTES + 1);
		if (body.length > MAX_BYTES) {
			Rejection.send(request, response, HttpStatus.CONTENT_TOO_LARGE,
					"Request body is larger than " + MAX_BYTES + " bytes");
			return;
		}
		if (isJsonNull(body, charset(request))) {
			response.sendError(HttpServletResponse.SC_BAD_REQUEST);
			return;
		}
		chain.doFilter(new BufferedRequest(request, body), response);
	}

	/**
	 * Tries the bytes as they are, where Jackson detects the Unicode encoding, and as text
	 * in the declared charset, which is how Spring reads them.
	 */
	private static boolean isJsonNull(byte[] body, Charset declared) {
		return isNull(() -> JSON.readTree(body)) || isNull(() -> JSON.readTree(new String(body, declared)));
	}

	private static boolean isNull(Supplier<JsonNode> read) {
		try {
			return read.get().isNull();
		}
		catch (JacksonException ex) {
			// Not JSON: left for the GraphQL handler to reject.
			return false;
		}
	}

	/** The charset the request declares; UTF-8 if it declares none or one Java does not have. */
	private static Charset charset(HttpServletRequest request) {
		String encoding = request.getCharacterEncoding();
		try {
			return encoding == null ? StandardCharsets.UTF_8 : Charset.forName(encoding);
		}
		catch (IllegalArgumentException ex) {
			return StandardCharsets.UTF_8;
		}
	}

	/** Gives the rest of the chain the body that was already read. */
	private static final class BufferedRequest extends HttpServletRequestWrapper {

		private final ByteArrayInputStream body;

		private final ServletInputStream stream;

		private BufferedRequest(HttpServletRequest request, byte[] bytes) {
			super(request);
			this.body = new ByteArrayInputStream(bytes);
			this.stream = new ServletInputStream() {

				@Override
				public int read() {
					return BufferedRequest.this.body.read();
				}

				@Override
				public int read(byte[] target, int offset, int length) {
					return BufferedRequest.this.body.read(target, offset, length);
				}

				@Override
				public boolean isFinished() {
					return BufferedRequest.this.body.available() == 0;
				}

				@Override
				public boolean isReady() {
					return true;
				}

				@Override
				public void setReadListener(ReadListener listener) {
					throw new IllegalStateException("The buffered body is read synchronously");
				}

			};
		}

		@Override
		public ServletInputStream getInputStream() {
			return this.stream;
		}

		@Override
		public BufferedReader getReader() {
			String encoding = getCharacterEncoding();
			Charset charset = encoding == null ? StandardCharsets.UTF_8 : Charset.forName(encoding);
			return new BufferedReader(new InputStreamReader(this.stream, charset));
		}

	}

}
