package com.building.data.services.testBuilding.browser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.graphql.server.webmvc.GraphiQlHandler;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * Serves Spring for GraphQL's GraphiQL page at /graphiql with one line changed. As it
 * comes, the page always starts with empty headers, so after a reload it opens a new tab
 * without the API key and cannot read the schema. Left unset, GraphiQL restores the saved
 * header.
 */
@Configuration(proxyBeanMethods = false)
class GraphiQlConfig {

	static final String ORIGINAL = "initialHeaders: initialHeaders,";

	/** The page's own starting headers only carry a CSRF token, which this service has no use for. */
	static final String CHANGED = "initialHeaders: undefined,";

	@Bean
	RouterFunction<ServerResponse> graphiQl(@Value("${spring.graphql.http.path:/graphql}") String graphQlPath)
			throws IOException {
		GraphiQlHandler handler = new GraphiQlHandler(graphQlPath, null,
				new ByteArrayResource(page().getBytes(StandardCharsets.UTF_8)));
		return RouterFunctions.route().GET("/graphiql", handler::handleRequest).build();
	}

	private static String page() throws IOException {
		return changed(new ClassPathResource("graphiql/index.html").getContentAsString(StandardCharsets.UTF_8));
	}

	/** Fails at startup if an upgrade has changed the line, rather than losing the change. */
	static String changed(String page) {
		if (!page.contains(ORIGINAL)) {
			throw new IllegalStateException("The GraphiQL page no longer has the line: " + ORIGINAL);
		}
		return page.replace(ORIGINAL, CHANGED);
	}

}
