package com.building.data.services.testBuilding.mcp;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.springframework.beans.factory.config.BeanPostProcessor;

/**
 * Forbids undeclared arguments in every tool's input schema. Each call is validated against
 * that schema, so a misspelled argument becomes a tool error naming it, see
 * {@link ToolErrorTexts}.
 * <p>
 * {@code @McpTool} has no option for this, so the tool lists Spring AI builds are
 * rewritten here. A call that leaves out {@code arguments} altogether is also given an
 * empty set, which Spring AI's handler needs.
 */
class StrictToolSchemas implements BeanPostProcessor {

	@Override
	public Object postProcessAfterInitialization(Object bean, String beanName) {
		if (bean instanceof List<?> list && !list.isEmpty()
				&& list.stream().allMatch(SyncToolSpecification.class::isInstance)) {
			return list.stream().map(SyncToolSpecification.class::cast).map(StrictToolSchemas::strict).toList();
		}
		return bean;
	}

	private static SyncToolSpecification strict(SyncToolSpecification specification) {
		Tool tool = specification.tool();
		Map<String, Object> schema = new LinkedHashMap<>(tool.inputSchema());
		schema.put("additionalProperties", false);
		Tool strict = new Tool(tool.name(), tool.title(), tool.description(), schema, tool.outputSchema(),
				tool.annotations(), tool.meta(), tool.icons());
		return new SyncToolSpecification(strict, (exchange, request) -> {
			CallToolRequest complete = withArguments(request);
			CallToolResult refusal = ToolErrorTexts.refusal(strict, complete.arguments());
			return refusal != null ? refusal
					: ToolErrorTexts.once(specification.callHandler().apply(exchange, complete));
		});
	}

	private static CallToolRequest withArguments(CallToolRequest request) {
		return request.arguments() != null ? request
				: CallToolRequest.builder(request.name()).arguments(Map.of()).meta(request.meta()).build();
	}

}
