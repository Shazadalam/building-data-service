package com.building.data.services.testBuilding.access;

import java.io.IOException;
import java.util.Collections;

import com.building.data.services.testBuilding.mcp.OriginValidator;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.RequestPath;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * Answers 403 to an MCP request from an origin that is not local, preflight or not. It runs
 * first: Spring's CORS handling lets an origin that matches the Host header through, and
 * fails with a server error on a port it cannot parse.
 */
class McpOriginFilter extends OncePerRequestFilter {

	private final PathPattern mcpPath;

	McpOriginFilter(String mcpPath) {
		this.mcpPath = PathPatternParser.defaultInstance.parse(mcpPath);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		var path = RequestPath.parse(request.getRequestURI(), request.getContextPath()).pathWithinApplication();
		if (this.mcpPath.matches(path) && !Collections.list(request.getHeaders(HttpHeaders.ORIGIN))
				.stream().allMatch(OriginValidator::allows)) {
			Rejection.send(request, response, HttpStatus.FORBIDDEN,
					"Origin not allowed; only localhost, 127.0.0.1 and [::1] may call /mcp");
			return;
		}
		chain.doFilter(request, response);
	}

}
