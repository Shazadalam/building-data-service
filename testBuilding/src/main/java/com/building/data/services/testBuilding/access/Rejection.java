package com.building.data.services.testBuilding.access;

import java.io.IOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes the answer to a request that a filter turns away: the fields of Spring Boot's
 * error body and a message saying why. Messages are fixed text, never anything the caller
 * sent.
 */
public final class Rejection {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private Rejection() {
	}

	public static void send(HttpServletRequest request, HttpServletResponse response, HttpStatus status,
			String message) throws IOException {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("timestamp", Instant.now().truncatedTo(ChronoUnit.MILLIS).toString());
		body.put("status", status.value());
		body.put("error", status.getReasonPhrase());
		body.put("path", request.getRequestURI());
		body.put("message", message);
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.getOutputStream().write(JSON.writeValueAsBytes(body));
	}

}
