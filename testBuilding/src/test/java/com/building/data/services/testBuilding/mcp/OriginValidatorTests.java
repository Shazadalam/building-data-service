package com.building.data.services.testBuilding.mcp;

import java.util.List;
import java.util.Map;

import io.modelcontextprotocol.server.transport.ServerTransportSecurityException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OriginValidatorTests {

	private final OriginValidator validator = new OriginValidator();

	@ParameterizedTest
	@ValueSource(strings = { "http://localhost", "http://localhost:3000", "https://localhost",
			"https://localhost:8443", "http://127.0.0.1", "http://127.0.0.1:5173", "https://127.0.0.1",
			"https://127.0.0.1:8443", "http://[::1]", "http://[::1]:3000", "https://[::1]", "https://[::1]:8443" })
	void allowsLocalOrigins(String origin) {
		assertThatCode(() -> validate("Origin", origin)).doesNotThrowAnyException();
	}

	@ParameterizedTest
	@ValueSource(strings = { "http://evil.example", "http://localhost.evil.example",
			"http://127.0.0.1.evil.example", "http://evil.example/localhost", "http://localhost@evil.example",
			"http://localhost:3000.evil.example", "http://localhost:", "http://localhost/", "http://192.168.1.10",
			"ftp://localhost", "localhost", "null", "", " " })
	void rejectsEverythingElse(String origin) {
		assertRejected(() -> validate("Origin", origin));
	}

	@Test
	void findsTheHeaderWhateverItsCase() {
		assertRejected(() -> validate("origin", "http://evil.example"));
		assertRejected(() -> validate("ORIGIN", ""));
	}

	@Test
	void everyValueMustBeLocal() {
		assertRejected(() -> this.validator
				.validateHeaders(Map.of("Origin", List.of("http://localhost", "http://evil.example"))));
	}

	@Test
	void allowsARequestWithNoOrigin() {
		assertThatCode(() -> this.validator.validateHeaders(Map.of("Host", List.of("evil.example"))))
				.doesNotThrowAnyException();
	}

	private void validate(String name, String value) throws ServerTransportSecurityException {
		this.validator.validateHeaders(Map.of(name, List.of(value)));
	}

	private static void assertRejected(ThrowingCallable call) {
		assertThatThrownBy(call).isInstanceOfSatisfying(ServerTransportSecurityException.class,
				e -> assertThat(e.getStatusCode()).isEqualTo(403));
	}

}
