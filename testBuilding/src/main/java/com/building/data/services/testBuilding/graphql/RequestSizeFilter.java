package com.building.data.services.testBuilding.graphql;

import java.io.IOException;
import com.building.data.services.testBuilding.access.BufferedRequest;
import com.building.data.services.testBuilding.access.Rejection;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.RequestPath;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * Answers 413 to a GraphQL request body over {@link #MAX_BYTES}. A response repeats each
 * alias once per element, so long aliases in a large request give a huge response.
 * <p>
 * The body is counted as it is read, so a missing or wrong {@code Content-Length} makes
 * no difference.
 * <p>
 * Also says why a request was refused, see {@link GraphQlRejections}. It is done here
 * because this filter has the body.
 */
@Component
class RequestSizeFilter extends OncePerRequestFilter {

	static final int MAX_BYTES = 10_240;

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
		GraphQlRejections.handle(request, response, body,
				(held) -> chain.doFilter(new BufferedRequest(request, body), held));
	}

}
