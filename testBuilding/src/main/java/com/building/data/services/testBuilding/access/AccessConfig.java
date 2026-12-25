package com.building.data.services.testBuilding.access;

import java.util.List;

import com.building.data.services.testBuilding.mcp.OriginValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

/** Who may call the service: the origin on /mcp first, then CORS, then the API key. */
@Configuration(proxyBeanMethods = false)
class AccessConfig {

	private static final Logger log = LoggerFactory.getLogger(AccessConfig.class);

	@Bean
	FilterRegistrationBean<McpOriginFilter> mcpOriginFilter(
			@Value("${spring.ai.mcp.server.streamable-http.mcp-endpoint:/mcp}") String mcpPath) {
		FilterRegistrationBean<McpOriginFilter> registration = new FilterRegistrationBean<>(
				new McpOriginFilter(mcpPath));
		registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
		return registration;
	}

	/** Ahead of the key check, so that a browser can read a 401. */
	@Bean
	FilterRegistrationBean<CorsFilter> mcpCorsFilter(
			@Value("${spring.ai.mcp.server.streamable-http.mcp-endpoint:/mcp}") String mcpPath) {
		CorsConfiguration cors = new CorsConfiguration() {

			@Override
			public String checkOrigin(String origin) {
				return origin != null && OriginValidator.allows(origin) ? origin : null;
			}

		};
		cors.setAllowedMethods(List.of("GET", "POST", "DELETE"));
		cors.setAllowedHeaders(List.of("Content-Type", "Accept", ApiKeyFilter.HEADER, "Mcp-Session-Id",
				"Mcp-Protocol-Version", "Last-Event-ID"));
		cors.setExposedHeaders(List.of("Mcp-Session-Id"));
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration(mcpPath, cors);
		FilterRegistrationBean<CorsFilter> registration = new FilterRegistrationBean<>(new CorsFilter(source));
		registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 1);
		return registration;
	}

	@Bean
	FilterRegistrationBean<ApiKeyFilter> apiKeyFilter(@Value("${building.api-key:}") String key,
			@Value("${spring.graphql.http.path:/graphql}") String graphQlPath,
			@Value("${spring.ai.mcp.server.streamable-http.mcp-endpoint:/mcp}") String mcpPath) {
		if (key.isBlank()) {
			log.warn("BUILDING_API_KEY is not set: /graphql and /mcp are open to anyone who can reach them");
		}
		FilterRegistrationBean<ApiKeyFilter> registration = new FilterRegistrationBean<>(
				new ApiKeyFilter(key, graphQlPath, mcpPath));
		registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 2);
		return registration;
	}

}
