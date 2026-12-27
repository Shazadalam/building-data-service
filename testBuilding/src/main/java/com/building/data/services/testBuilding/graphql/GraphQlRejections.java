package com.building.data.services.testBuilding.graphql;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;

import com.building.data.services.testBuilding.access.Rejection;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Says why a GraphQL request was refused. Spring GraphQL still decides what to refuse: its
 * refusal is held back and sent again with a message.
 * <p>
 * Two bodies are refused here instead: the JSON value {@code null}, which would end in a
 * server error, and a {@code query} that is a number or a boolean, which would be read as
 * query text.
 */
final class GraphQlRejections {

	static final String EMPTY = "Request body is empty";

	static final String NOT_AN_OBJECT = "Request body is not a JSON object";

	static final String NO_QUERY = "Request body has no \"query\" string";

	static final String USE_POST = "Use POST for /graphql";

	static final String NOT_JSON_CONTENT = "Content-Type must be application/json";

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private GraphQlRejections() {
	}

	/** The rest of the filter chain, given the response to write to. */
	interface Next {

		void handle(HttpServletResponse response) throws ServletException, IOException;

	}

	static void handle(HttpServletRequest request, HttpServletResponse response, byte[] body, Next next)
			throws ServletException, IOException {
		JsonNode json = read(body, charset(request));
		if (json != null && json.isNull()) {
			Rejection.send(request, response, HttpStatus.BAD_REQUEST, NOT_AN_OBJECT);
			return;
		}
		if (isPost(request) && isReadableJson(request.getContentType()) && hasScalarQuery(json)) {
			Rejection.send(request, response, HttpStatus.BAD_REQUEST, NO_QUERY);
			return;
		}
		HeldError held = new HeldError(response);
		next.handle(held);
		// An asynchronous answer is written later, so its errors must no longer be held.
		held.holding = false;
		if (request.isAsyncStarted() || response.isCommitted()) {
			if (held.error != 0) {
				response.sendError(held.error);
			}
			return;
		}
		int status = held.error != 0 ? held.error : response.getStatus();
		String message = message(request, status, json);
		if (message != null) {
			Rejection.send(request, response, HttpStatus.valueOf(status), message);
		}
		else if (held.error != 0) {
			response.sendError(held.error);
		}
	}

	/** Null when there is nothing to add to the refusal. */
	private static String message(HttpServletRequest request, int status, JsonNode json) {
		if (status == HttpStatus.METHOD_NOT_ALLOWED.value() && HttpMethod.GET.matches(request.getMethod())) {
			return USE_POST;
		}
		if (status == HttpStatus.UNSUPPORTED_MEDIA_TYPE.value() && !isJsonType(request.getContentType())) {
			return NOT_JSON_CONTENT;
		}
		if (status != HttpStatus.BAD_REQUEST.value() || !isPost(request)) {
			return null;
		}
		if (json != null && json.isMissingNode()) {
			return EMPTY;
		}
		if (json == null || !json.isObject()) {
			return NOT_AN_OBJECT;
		}
		return json.path("query").isString() ? null : NO_QUERY;
	}

	private static boolean isPost(HttpServletRequest request) {
		return HttpMethod.POST.matches(request.getMethod());
	}

	/** The types Spring GraphQL reads, whatever their parameters say. */
	private static boolean isJsonType(String contentType) {
		if (contentType == null) {
			return false;
		}
		String type = contentType.split(";", 2)[0].strip();
		return type.equalsIgnoreCase(MediaType.APPLICATION_JSON_VALUE)
				|| type.equalsIgnoreCase("application/graphql");
	}

	/** As {@link #isJsonType}, and with parameters that Spring can parse. */
	private static boolean isReadableJson(String contentType) {
		if (!isJsonType(contentType)) {
			return false;
		}
		try {
			MediaType.parseMediaType(contentType);
			return true;
		}
		catch (IllegalArgumentException ex) {
			return false;
		}
	}

	private static boolean hasScalarQuery(JsonNode json) {
		if (json == null) {
			return false;
		}
		JsonNode query = json.path("query");
		return query.isNumber() || query.isBoolean();
	}

	/**
	 * Tries the bytes as they are, where Jackson detects the Unicode encoding, and as text
	 * in the declared charset, which is how Spring reads them. A blank body gives a missing
	 * node; a body that is not JSON gives null.
	 */
	private static JsonNode read(byte[] body, Charset declared) {
		JsonNode json = parse(() -> JSON.readTree(body));
		return json != null ? json : parse(() -> JSON.readTree(new String(body, declared)));
	}

	private static JsonNode parse(Supplier<JsonNode> read) {
		try {
			return read.get();
		}
		catch (JacksonException ex) {
			return null;
		}
	}

	/** The charset the request declares; UTF-8 if it declares none or one Java does not have. */
	private static Charset charset(HttpServletRequest request) {
		String encoding = request.getCharacterEncoding();
		try {
			return encoding == null ? StandardCharsets.UTF_8 : Charset.forName(encoding);
		}
		catch (IllegalArgumentException ex) {
			return StandardCharsets.UTF_8;
		}
	}

	/** Keeps an error from being sent until its message is known, while {@code holding}. */
	private static final class HeldError extends HttpServletResponseWrapper {

		private boolean holding = true;

		private int error;

		HeldError(HttpServletResponse response) {
			super(response);
		}

		@Override
		public void sendError(int status) throws IOException {
			if (this.holding) {
				this.error = status;
			}
			else {
				super.sendError(status);
			}
		}

		@Override
		public void sendError(int status, String message) throws IOException {
			if (this.holding) {
				this.error = status;
			}
			else {
				super.sendError(status, message);
			}
		}

	}

}
