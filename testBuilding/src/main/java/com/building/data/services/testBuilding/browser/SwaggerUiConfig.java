package com.building.data.services.testBuilding.browser;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * Hides the demo page inside the Swagger UI files, which shows another service's API from
 * the internet. This service's page is /swagger-ui.html.
 */
@Configuration(proxyBeanMethods = false)
class SwaggerUiConfig {

	@Bean
	RouterFunction<ServerResponse> swaggerUiDemoPage() {
		return RouterFunctions.route()
				.GET("/webjars/swagger-ui/*/index.html", request -> ServerResponse.notFound().build())
				.build();
	}

}
