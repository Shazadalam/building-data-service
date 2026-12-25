package com.building.data.services.testBuilding.mcp;

import java.util.List;
import java.util.Map;

import com.building.data.services.testBuilding.TestBuildingApplication;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Icon;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import io.modelcontextprotocol.spec.McpSchema.ToolAnnotations;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.InstanceOfAssertFactories.LIST;

class StrictToolSchemasTests {

	private final StrictToolSchemas processor = new StrictToolSchemas();

	@Test
	void forbidsExtraArgumentsAndKeepsEverythingElse() {
		Map<String, Object> schema = Map.of("type", "object", "properties", Map.of("id", Map.of("type", "string")),
				"required", List.of("id"));
		Tool tool = new Tool("name", "title", "description", schema, Map.of("type", "object"),
				ToolAnnotations.builder().readOnlyHint(true).build(), Map.of("key", "value"),
				List.of(Icon.builder("http://localhost/icon.png").build()));
		SyncToolSpecification specification = new SyncToolSpecification(tool,
				(exchange, request) -> CallToolResult.builder().build());

		Object result = this.processor.postProcessAfterInitialization(List.of(specification), "tools");

		assertThat(result).asInstanceOf(LIST).singleElement()
				.isInstanceOfSatisfying(SyncToolSpecification.class, strict -> {
					assertThat(strict.callHandler()).isSameAs(specification.callHandler());
					assertThat(strict.tool().inputSchema()).containsEntry("additionalProperties", false)
							.containsAllEntriesOf(schema)
							.hasSize(schema.size() + 1);
					assertThat(strict.tool()).usingRecursiveComparison().ignoringFields("inputSchema")
							.isEqualTo(tool);
				});
		assertThat(tool.inputSchema()).doesNotContainKey("additionalProperties");
	}

	@Test
	void leavesOtherBeansAlone() {
		for (Object bean : List.of("text", List.of(), List.of("a", "b"))) {
			assertThat(this.processor.postProcessAfterInitialization(bean, "bean")).isSameAs(bean);
		}
	}

	@Nested
	@SpringBootTest(classes = TestBuildingApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
	class RunningServer {

		@LocalServerPort
		int port;

		@Test
		void namesEveryUnknownArgument() {
			try (McpSyncClient client = McpClient
					.sync(HttpClientStreamableHttpTransport.builder("http://localhost:" + this.port).build())
					.build()) {
				client.initialize();

				CallToolResult result = client.callTool(CallToolRequest.builder("list_elements")
						.arguments(Map.of("one", 1, "two", 2, "three", 3))
						.build());

				assertThat(result.isError()).isTrue();
				assertThat(((TextContent) result.content().getFirst()).text()).contains("'one'", "'two'", "'three'");
			}
		}

	}

}
