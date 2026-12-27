package com.building.data.services.testBuilding.mcp;

import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.McpServer;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.ai.mcp.customizer.McpServerCustomizer;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStreamableServerTransportProvider;
import org.springframework.beans.factory.annotation.Qualifier;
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

	/** {@link ToolErrorTexts} validates instead, to word the error itself. */
	@Bean
	McpServerCustomizer<McpServer.SyncSpecification<?>> toolValidationInTheWrapper() {
		return server -> server.validateToolInputs(false);
	}

	@Bean
	McpServerCustomizer<WebMvcStreamableServerTransportProvider.Builder> unknownToolName(
			@Qualifier("mcpServerJsonMapper") JsonMapper jsonMapper) {
		return transport -> transport.jsonMapper(new UnknownToolName(new JacksonMcpJsonMapper(jsonMapper)));
	}

}
