package com.building.data.services.testBuilding.browser;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import com.building.data.services.testBuilding.TestBuildingApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

@SpringBootTest(classes = TestBuildingApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GraphiQlConfigTests {

	@LocalServerPort
	int port;

	@Test
	void servesTheChangedPage() throws IOException, InterruptedException {
		HttpResponse<String> reply = HttpClient.newBuilder()
				.followRedirects(HttpClient.Redirect.NORMAL)
				.build()
				.send(HttpRequest.newBuilder(URI.create("http://localhost:" + this.port + "/graphiql")).build(),
						HttpResponse.BodyHandlers.ofString());

		assertThat(reply.statusCode()).isEqualTo(200);
		assertThat(reply.uri().getQuery()).isEqualTo("path=/graphql");
		assertThat(reply.body()).contains("initialHeaders: undefined,")
				.doesNotContain("initialHeaders: initialHeaders");
	}

	@Test
	void refusesAPageWithoutTheLineToChange() {
		assertThatIllegalStateException().isThrownBy(() -> GraphiQlConfig.changed("<html></html>"));
	}

}
