package com.building.data.services.testBuilding.mcp;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class McpArgumentsConfig {

	/**
	 * Registers {@link StrictToolSchemas}, which makes both MCP tools reject arguments
	 * they do not declare. Spring passes each bean it creates to this post-processor,
	 * which rewrites the lists of tools and returns every other bean unchanged.
	 * <p>
	 * Static, so Spring can register the post-processor early without first creating
	 * this configuration class.
	 */
	@Bean
	static StrictToolSchemas strictToolSchemas() {
		return new StrictToolSchemas();
	}

}
