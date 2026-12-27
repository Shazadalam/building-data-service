package com.building.data.services.testBuilding.mcp;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class McpErrorConfig {

	/** Static, so Spring can register the post-processor before it creates the MCP routes. */
	@Bean
	static McpErrorBodies mcpErrorBodies() {
		return new McpErrorBodies();
	}

}
