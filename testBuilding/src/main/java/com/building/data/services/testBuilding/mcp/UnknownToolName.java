package com.building.data.services.testBuilding.mcp;

import java.io.IOException;

import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema.JSONRPCResponse;
import io.modelcontextprotocol.spec.McpSchema.JSONRPCResponse.JSONRPCError;

/**
 * Names the tool in the error for an unknown one. The SDK writes the fixed text
 * "Unknown tool: invalid_tool_name" and puts the name only in the error data, so the
 * message is corrected as the reply is written. Everything else is left to the wrapped
 * mapper.
 */
class UnknownToolName implements McpJsonMapper {

	private static final String PLACEHOLDER = "Unknown tool: invalid_tool_name";

	private static final String DATA_PREFIX = "Tool not found: ";

	private final McpJsonMapper mapper;

	UnknownToolName(McpJsonMapper mapper) {
		this.mapper = mapper;
	}

	@Override
	public String writeValueAsString(Object value) throws IOException {
		return this.mapper.writeValueAsString(named(value));
	}

	@Override
	public byte[] writeValueAsBytes(Object value) throws IOException {
		return this.mapper.writeValueAsBytes(named(value));
	}

	private static Object named(Object value) {
		if (value instanceof JSONRPCResponse response && response.error() != null
				&& PLACEHOLDER.equals(response.error().message())
				&& response.error().data() instanceof String data && data.startsWith(DATA_PREFIX)) {
			JSONRPCError error = new JSONRPCError(response.error().code(),
					"Unknown tool: " + data.substring(DATA_PREFIX.length()), data);
			return JSONRPCResponse.error(response.id(), error);
		}
		return value;
	}

	@Override
	public <T> T readValue(String content, Class<T> type) throws IOException {
		return this.mapper.readValue(content, type);
	}

	@Override
	public <T> T readValue(byte[] content, Class<T> type) throws IOException {
		return this.mapper.readValue(content, type);
	}

	@Override
	public <T> T readValue(String content, TypeRef<T> type) throws IOException {
		return this.mapper.readValue(content, type);
	}

	@Override
	public <T> T readValue(byte[] content, TypeRef<T> type) throws IOException {
		return this.mapper.readValue(content, type);
	}

	@Override
	public <T> T convertValue(Object value, Class<T> type) {
		return this.mapper.convertValue(value, type);
	}

	@Override
	public <T> T convertValue(Object value, TypeRef<T> type) {
		return this.mapper.convertValue(value, type);
	}

}
