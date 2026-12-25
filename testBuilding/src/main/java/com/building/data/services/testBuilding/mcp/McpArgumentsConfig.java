package com.building.data.services.testBuilding.mcp;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class McpArgumentsConfig {

	// Static, so the post-processor exists before the tool lists are created.
	@Bean
	static StrictToolSchemas strictToolSchemas() {
		return new StrictToolSchemas();
	}

}
