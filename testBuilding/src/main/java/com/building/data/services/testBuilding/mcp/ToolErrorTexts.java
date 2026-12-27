package com.building.data.services.testBuilding.mcp;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import io.modelcontextprotocol.util.ToolInputValidator;

/**
 * The text of a tool error. The SDK's validator still decides which calls are refused;
 * only its wording is replaced, so the SDK's own check is turned off in
 * {@link McpArgumentsConfig}.
 */
final class ToolErrorTexts {

	/** A message followed by itself, which Spring AI builds from an exception and its cause. */
	private static final Pattern REPEATED = Pattern.compile("(?s)(.*)\\R\\1");

	private ToolErrorTexts() {
	}

	/** The error for a call the tool's schema does not allow, or null if it does. */
	static CallToolResult refusal(Tool tool, Map<String, Object> arguments) {
		if (ToolInputValidator.validate(tool, arguments, true, McpJsonDefaults.getSchemaValidator()) == null) {
			return null;
		}
		return error(String.join("; ", mistakes(tool.inputSchema(), arguments)));
	}

	/** Says a repeated error message once; anything else is returned unchanged. */
	static CallToolResult once(CallToolResult result) {
		if (!Boolean.TRUE.equals(result.isError()) || result.content().size() != 1
				|| !(result.content().getFirst() instanceof TextContent content)) {
			return result;
		}
		Matcher repeated = REPEATED.matcher(content.text());
		return repeated.matches() ? error(repeated.group(1)) : result;
	}

	private static CallToolResult error(String text) {
		return CallToolResult.builder().addTextContent(text).isError(true).build();
	}

	private static List<String> mistakes(Map<String, Object> schema, Map<String, Object> arguments) {
		Map<?, ?> properties = schema.get("properties") instanceof Map<?, ?> map ? map : Map.of();
		List<String> mistakes = new ArrayList<>();
		if (schema.get("required") instanceof List<?> required) {
			required.stream()
					.filter(name -> arguments.get(name) == null)
					.forEach(name -> mistakes.add("Missing argument '" + name + "'"));
		}
		arguments.forEach((name, value) -> {
			if (!(properties.get(name) instanceof Map<?, ?> property)) {
				mistakes.add("Unknown argument '" + name + "'");
			}
			else if (value != null) {
				if (property.get("enum") instanceof List<?> allowed) {
					if (!allowed.contains(value)) {
						mistakes.add("Argument '" + name + "' must be one of "
								+ String.join(", ", allowed.stream().map(String::valueOf).toList()));
					}
				}
				else if ("string".equals(property.get("type")) && !(value instanceof String)) {
					mistakes.add("Argument '" + name + "' must be a string");
				}
			}
		});
		// A rule this class has no words for still has to give a text.
		if (mistakes.isEmpty()) {
			mistakes.add("Invalid arguments");
		}
		return mistakes;
	}

}
