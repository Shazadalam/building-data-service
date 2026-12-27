package com.building.data.services.testBuilding.mcp;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ToolErrorTextsTests {

	private static final Tool TOOL = Tool.builder("tool",
			Map.of("type", "object",
					"properties", Map.of("id", Map.of("type", "string"),
							"kind", Map.of("type", "string", "enum", List.of("A", "B")),
							"size", Map.of("type", "integer")),
					"required", List.of("id"), "additionalProperties", false))
			.build();

	@Test
	void allowsWhatTheSchemaAllows() {
		assertThat(ToolErrorTexts.refusal(TOOL, Map.of("id", "x", "kind", "A", "size", 1))).isNull();
	}

	@Test
	void listsEveryMistake() {
		CallToolResult refusal = ToolErrorTexts.refusal(TOOL, Map.of("kind", "C", "nme", 1));

		assertThat(refusal.isError()).isTrue();
		assertThat(text(refusal).split("; ")).containsExactlyInAnyOrder("Missing argument 'id'",
				"Argument 'kind' must be one of A, B", "Unknown argument 'nme'");
	}

	@Test
	void treatsNullAsLeftOutAndNamesTheWrongType() {
		Map<String, Object> arguments = new HashMap<>();
		arguments.put("id", null);

		assertThat(text(ToolErrorTexts.refusal(TOOL, arguments))).isEqualTo("Missing argument 'id'");
		assertThat(text(ToolErrorTexts.refusal(TOOL, Map.of("id", 5)))).isEqualTo("Argument 'id' must be a string");
	}

	@Test
	void stillHasATextForARuleItDoesNotKnow() {
		assertThat(text(ToolErrorTexts.refusal(TOOL, Map.of("id", "x", "size", "big"))))
				.isEqualTo("Invalid arguments");
	}

	@Test
	void saysARepeatedErrorOnce() {
		assertThat(text(ToolErrorTexts.once(result("No element\r\nNo element", true)))).isEqualTo("No element");
		assertThat(text(ToolErrorTexts.once(result("one\ntwo", true)))).isEqualTo("one\ntwo");
		assertThat(text(ToolErrorTexts.once(result("same\nsame", false)))).isEqualTo("same\nsame");
	}

	private static CallToolResult result(String text, boolean error) {
		return CallToolResult.builder().addTextContent(text).isError(error).build();
	}

	private static String text(CallToolResult result) {
		return ((TextContent) result.content().getFirst()).text();
	}

}
