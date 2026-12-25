package com.building.data.services.testBuilding.access;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;

/** The filters as registered. A raw socket, so that Host and Origin can be anything. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "building.api-key=secret")
@ExtendWith(OutputCaptureExtension.class)
class AccessConfigTests {

	@LocalServerPort
	int port;

	private String send(String method, String host, String origin) throws IOException {
		try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), this.port)) {
			socket.setSoTimeout(10_000);
			String request = method + " /mcp HTTP/1.1\r\nHost: " + host + "\r\nOrigin: " + origin
					+ "\r\nAccess-Control-Request-Method: POST\r\nContent-Length: 0\r\nConnection: close\r\n\r\n";
			socket.getOutputStream().write(request.getBytes(StandardCharsets.ISO_8859_1));
			return new String(socket.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1);
		}
	}

	@ParameterizedTest
	@CsvSource({
			"OPTIONS, evil.example, http://evil.example",
			"POST, evil.example, http://evil.example",
			"OPTIONS, localhost, http://localhost:99999999999",
			"POST, localhost, http://localhost:99999999999",
			"POST, localhost, http://localhost:65536"
	})
	void aBadOriginIsForbiddenWhateverTheHost(String method, String host, String origin,
			CapturedOutput output) throws IOException {
		assertThat(send(method, host, origin)).startsWith("HTTP/1.1 403");
		assertThat(output.getAll()).doesNotContain("IllegalStateException");
	}

	@Test
	void aLocalPreflightSucceeds() throws IOException {
		assertThat(send("OPTIONS", "localhost", "http://localhost:3000")).startsWith("HTTP/1.1 200")
				.contains("Access-Control-Allow-Origin: http://localhost:3000");
	}

}
