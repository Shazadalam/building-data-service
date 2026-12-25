package com.building.data.services.testBuilding.access;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import com.building.data.services.testBuilding.mcp.OriginValidator;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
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
		this.key = key.strip().getBytes(StandardCharsets.UTF_8);
		this.graphQlPath = PathPatternParser.defaultInstance.parse(graphQlPath);
		this.mcpPath = PathPatternParser.defaultInstance.parse(mcpPath);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		// Matched as Spring routes, so encoded spellings of a path are covered.
		var path = RequestPath.parse(request.getRequestURI(), request.getContextPath()).pathWithinApplication();
		boolean mcp = this.mcpPath.matches(path);
		if (this.key.length == 0 || !(mcp || this.graphQlPath.matches(path))
				|| CorsUtils.isPreFlightRequest(request)) {
			chain.doFilter(request, response);
			return;
		}
		String origin = request.getHeader(HttpHeaders.ORIGIN);
		if (mcp && origin != null && !OriginValidator.allows(origin)) {
			response.sendError(HttpServletResponse.SC_FORBIDDEN);
			return;
		}
		String sent = request.getHeader(HEADER);
		if (sent == null || !MessageDigest.isEqual(sent.getBytes(StandardCharsets.UTF_8), this.key)) {
			response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
			return;
		}
		chain.doFilter(request, response);
	}

}
