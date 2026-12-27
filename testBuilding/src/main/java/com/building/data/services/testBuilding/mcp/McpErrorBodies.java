package com.building.data.services.testBuilding.mcp;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

import com.building.data.services.testBuilding.access.BufferedRequest;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.function.EntityResponse;
import org.springframework.web.servlet.function.HandlerFunction;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * Turns the errors of the MCP transport into plain JSON-RPC errors. The transport puts its
 * {@link McpError} exception into the response body, which serializes the stack trace.
 * <p>
 * Also answers 400 to a body that is the JSON value {@code null}, which the transport would
 * end in a server error.
 */
class McpErrorBodies implements BeanPostProcessor {

	/** The transport's own default limit on a request body. */
	private static final int MAX_BYTES = 16 * 1024 * 1024;

	private static final String ROUTES = "webMvcStreamableServerRouterFunction";

	private static final String NO_SESSION = "Session not found";

	private static final String INVALID_ACCEPT =
			"Invalid Accept headers. Expected TEXT_EVENT_STREAM and APPLICATION_JSON";

	private static final JsonMapper JSON = JsonMapper.builder().build();

	@Override
	@SuppressWarnings("unchecked")
	public Object postProcessAfterInitialization(Object bean, String beanName) {
		if (ROUTES.equals(beanName)) {
			return ((RouterFunction<ServerResponse>) bean).filter(McpErrorBodies::filter);
		}
		return bean;
	}

	static ServerResponse filter(ServerRequest incoming, HandlerFunction<ServerResponse> next) throws Exception {
		ServerRequest request = incoming;
		if (HttpMethod.POST.equals(request.method())) {
			// The transport parses Accept outside its own error handling.
			if (!readable(incoming.headers()::accept)) {
				return error(HttpStatus.BAD_REQUEST, McpSchema.ErrorCodes.METHOD_NOT_FOUND, INVALID_ACCEPT);
			}
			// One byte over the transport's limit, so that it still rejects a larger body.
			byte[] body = request.servletRequest().getInputStream().readNBytes(MAX_BYTES + 1);
			if (body.length <= MAX_BYTES && isJsonNull(body, request)) {
				return error(HttpStatus.BAD_REQUEST, McpSchema.ErrorCodes.INVALID_REQUEST, "Invalid message format");
			}
			// The transport reads the servlet request itself, so it gets one that still has the body.
			request = ServerRequest.create(new BufferedRequest(request.servletRequest(), body),
					request.messageConverters());
		}
		ServerResponse response = next.handle(request);
		if (response instanceof EntityResponse<?> entity && entity.entity() instanceof McpError failure) {
			var cause = failure.getJsonRpcError();
			return error(response.statusCode(), cause.code(), message(response.statusCode(), cause.message()));
		}
		return response;
	}

	/** Leaves out the session id the caller sent, and whatever an internal error says. */
	private static String message(HttpStatusCode status, String message) {
		if (status.value() == HttpStatus.INTERNAL_SERVER_ERROR.value()) {
			return "Internal server error";
		}
		return message.startsWith(NO_SESSION) ? NO_SESSION : message;
	}

	private static ServerResponse error(HttpStatusCode status, int code, String message) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("jsonrpc", McpSchema.JSONRPC_VERSION);
		body.put("id", null);
		Map<String, Object> error = new LinkedHashMap<>();
		error.put("code", code);
		error.put("message", message);
		body.put("error", error);
		return ServerResponse.status(status).contentType(MediaType.APPLICATION_JSON)
				.body(JSON.writeValueAsBytes(body));
	}

	/** A charset that cannot be read is left for the transport to reject. */
	private static boolean isJsonNull(byte[] body, ServerRequest request) {
		try {
			Charset charset = request.headers().contentType().map(MediaType::getCharset).orElse(StandardCharsets.UTF_8);
			return JSON.readTree(new String(body, charset)).isNull();
		}
		catch (JacksonException | IllegalArgumentException ex) {
			// Not JSON, or a bad Content-Type.
			return false;
		}
	}

	private static boolean readable(Supplier<?> header) {
		try {
			header.get();
			return true;
		}
		catch (IllegalArgumentException ex) {
			return false;
		}
	}

}
