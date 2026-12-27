package com.building.data.services.testBuilding.access;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.RequestPath;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * Answers 401 to a request for GraphQL or MCP that does not send the configured key, before
 * the body is read. With a blank key every request passes. CORS preflight requests pass, as
 * browsers send them without custom headers.
 */
class ApiKeyFilter extends OncePerRequestFilter {

	static final String HEADER = "X-API-Key";

	private final byte[] key;

	private final PathPattern graphQlPath;

	private final PathPattern mcpPath;

	ApiKeyFilter(String key, String graphQlPath, String mcpPath) {
		// The server reads header bytes as ISO-8859-1, so another key could never match.
		if (!key.strip().chars().allMatch(c -> c >= ' ' && c <= '~')) {
			throw new IllegalArgumentException("BUILDING_API_KEY may only contain printable ASCII characters");
		}
		this.key = key.strip().getBytes(StandardCharsets.UTF_8);
		this.graphQlPath = PathPatternParser.defaultInstance.parse(graphQlPath);
		this.mcpPath = PathPatternParser.defaultInstance.parse(mcpPath);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		// Matched as Spring routes, so encoded spellings of a path are covered.
		var path = RequestPath.parse(request.getRequestURI(), request.getContextPath()).pathWithinApplication();
		if (this.key.length == 0 || !(this.mcpPath.matches(path) || this.graphQlPath.matches(path))
				|| CorsUtils.isPreFlightRequest(request)) {
			chain.doFilter(request, response);
			return;
		}
		String sent = request.getHeader(HEADER);
		if (sent == null || !MessageDigest.isEqual(sent.getBytes(StandardCharsets.UTF_8), this.key)) {
			Rejection.send(request, response, HttpStatus.UNAUTHORIZED, reason(sent, request));
			return;
		}
		chain.doFilter(request, response);
	}

	private static String reason(String sent, HttpServletRequest request) {
		if (sent != null) {
			return "Invalid API key in " + HEADER + " header";
		}
		String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
			return "Bearer tokens are not supported; send the API key in the " + HEADER + " header";
		}
		return "Missing " + HEADER + " header";
	}

}
