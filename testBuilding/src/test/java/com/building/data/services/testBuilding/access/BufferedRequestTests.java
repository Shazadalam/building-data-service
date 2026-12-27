package com.building.data.services.testBuilding.access;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import org.springframework.mock.web.MockHttpServletRequest;

class BufferedRequestTests {

	@Test
	void servesTheBytesItWasGiven() throws Exception {
		BufferedRequest request = new BufferedRequest(new MockHttpServletRequest(),
				"body".getBytes(StandardCharsets.UTF_8));

		assertThat(request.getInputStream().isFinished()).isFalse();
		assertThat(request.getReader().readLine()).isEqualTo("body");
		assertThat(request.getInputStream().isFinished()).isTrue();
	}

}
