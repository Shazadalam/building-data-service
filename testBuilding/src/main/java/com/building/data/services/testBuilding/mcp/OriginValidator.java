package com.building.data.services.testBuilding.mcp;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.modelcontextprotocol.server.transport.DefaultServerTransportSecurityValidator;
import io.modelcontextprotocol.server.transport.ServerTransportSecurityException;
import io.modelcontextprotocol.server.transport.ServerTransportSecurityValidator;

/**
 * Accepts requests with no {@code Origin} header or a local one, to stop web pages on
 * other sites from calling the MCP server through a browser.
 * <p>
 * Implements a type the MCP SDK has deprecated, because it is the only one the Spring AI
 * 2.1.1 transport builder accepts.
 */
@SuppressWarnings("deprecation")
public class OriginValidator implements ServerTransportSecurityValidator {

	private final ServerTransportSecurityValidator localOrigins = DefaultServerTransportSecurityValidator.builder()
			.allowedOrigins(localOriginPatterns())
			.build();

	/** The same rule as a yes or no, for the filters that run before the MCP transport. */
	public static boolean allows(String origin) {
		try {
			new OriginValidator().validateHeaders(Map.of("Origin", List.of(origin)));
			return true;
		}
		catch (ServerTransportSecurityException ex) {
			return false;
		}
	}

	@Override
	public void validateHeaders(Map<String, List<String>> headers) throws ServerTransportSecurityException {
		for (Map.Entry<String, List<String>> header : headers.entrySet()) {
			if (!header.getKey().equalsIgnoreCase("Origin")) {
				continue;
			}
			for (String origin : header.getValue()) {
				// The SDK validator treats a blank value like a missing header.
				if (origin.isBlank()) {
					throw new ServerTransportSecurityException(403, "Invalid Origin header");
				}
				this.localOrigins.validateHeaders(Map.of("Origin", List.of(origin)));
			}
		}
	}

	private static List<String> localOriginPatterns() {
		List<String> patterns = new ArrayList<>();
		for (String scheme : List.of("http", "https")) {
			for (String host : List.of("localhost", "127.0.0.1", "[::1]")) {
				patterns.add(scheme + "://" + host);
				patterns.add(scheme + "://" + host + ":*");
			}
		}
		return patterns;
	}

}
