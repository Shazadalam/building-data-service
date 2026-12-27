package com.building.data.services.testBuilding.mcp;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpSchema.JSONRPCResponse;
import io.modelcontextprotocol.spec.McpSchema.JSONRPCResponse.JSONRPCError;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UnknownToolNameTests {

	private final UnknownToolName mapper = new UnknownToolName(McpJsonDefaults.getMapper());

	@Test
	void namesTheUnknownTool() throws IOException {
		JSONRPCResponse response = error("Unknown tool: invalid_tool_name", "Tool not found: nope");

		assertThat(this.mapper.writeValueAsString(response)).contains("\"message\":\"Unknown tool: nope\"",
				"-32602");
		assertThat(new String(this.mapper.writeValueAsBytes(response), StandardCharsets.UTF_8))
				.contains("\"message\":\"Unknown tool: nope\"");
	}

	@Test
	void leavesOtherErrorsAlone() throws IOException {
		assertThat(this.mapper.writeValueAsString(error("Something else", "Tool not found: nope")))
				.contains("\"message\":\"Something else\"");
		assertThat(this.mapper.writeValueAsString(error("Unknown tool: invalid_tool_name", null)))
				.contains("invalid_tool_name");
	}

	private static JSONRPCResponse error(String message, Object data) {
		return JSONRPCResponse.error(1, new JSONRPCError(-32602, message, data));
	}

}
