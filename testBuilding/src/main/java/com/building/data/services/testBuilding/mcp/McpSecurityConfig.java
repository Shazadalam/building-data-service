package com.building.data.services.testBuilding.mcp;

import org.springframework.ai.mcp.customizer.McpServerCustomizer;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStreamableServerTransportProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class McpSecurityConfig {

	@Bean
	McpServerCustomizer<WebMvcStreamableServerTransportProvider.Builder> originCheck() {
		return builder -> builder.securityValidator(new OriginValidator());
	}

}
