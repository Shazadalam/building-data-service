package acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

import com.building.data.services.testBuilding.TestBuildingApplication;
import com.building.data.services.testBuilding.elements.ElementRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Acceptance test for specs/009-graphql-null-errors.md.
 * The rule about the queries in specs 001 to 008 is checked by the earlier
 * acceptance tests.
 * Human-owned: the agent must make it pass without changing it.
 */
@SpringBootTest(classes = TestBuildingApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class NullValueAcceptanceTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    int port;

    @MockitoSpyBean
    ElementRepository repository;

    private HttpResponse<String> send(String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/graphql"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode post(String query, Map<String, Object> variables, String operationName) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("query", query);
        body.put("variables", variables);
        body.put("operationName", operationName);
        HttpResponse<String> response = send(JSON.writeValueAsString(body));
        assertThat(response.statusCode()).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    private static Map<String, Object> nullFor(String name) {
        Map<String, Object> variables = new HashMap<>();
        variables.put(name, null);
        return variables;
    }

    private static void assertNoData(JsonNode response) {
        JsonNode data = response.path("data");
        assertThat(data.isMissingNode() || data.isNull()).as(response.toString()).isTrue();
    }

    private void assertNullRejected(String query, String variable) throws Exception {
        JsonNode response = post(query, nullFor(variable), null);

        assertThat(response.path("errors").toString())
                .contains("Variable '" + variable + "' must not be null")
                .doesNotContain("INTERNAL_ERROR");
        assertNoData(response);
    }

    private JsonNode assertAllowed(String query, Map<String, Object> variables) throws Exception {
        JsonNode response = post(query, variables, null);

        assertThat(response.path("errors").isMissingNode()).as(response.toString()).isTrue();
        return response.path("data");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "query($v: Boolean = true) { elements { name @include(if: $v) } }",
            "query($v: Boolean = false) { elements { name @skip(if: $v) } }",
            "query($v: Boolean = true) { elements @include(if: $v) { name } }",
            "query($v: Boolean = true) { elements { ... @include(if: $v) { name } } }",
            "query($v: Boolean = true) { elements { ...F @include(if: $v) } } fragment F on Element { name }",
            "query($v: Boolean = true) { elements { ...F } } "
                    + "fragment F on Element { host { ...G } } fragment G on Element { name @include(if: $v) }"
    })
    void aNullInADirectiveIsNamedAndFetchesNothing(String query) throws Exception {
        assertNullRejected(query, "v");

        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "query($v: ID = \"wall-L1-001\") { element(id: $v) { id } }",
            "query($v: String = \"Element\") { __type(name: $v) { name } }"
    })
    void aNullInARequiredArgumentIsNamed(String query) throws Exception {
        assertNullRejected(query, "v");

        verifyNoInteractions(repository);
    }

    @Test
    void theErrorNamesTheVariableThatIsNull() throws Exception {
        assertNullRejected("query($showNames: Boolean = true) { elements { name @include(if: $showNames) } }",
                "showNames");
    }

    @Test
    void oneRequiredUseIsEnoughToRejectIt() throws Exception {
        assertNullRejected("query($v: String = \"Element\") { elements(level: $v) { id } __type(name: $v) { name } }",
                "v");
    }

    @Test
    void onlyTheOperationThatRunsIsChecked() throws Exception {
        String query = "query A { elements { id } } "
                + "query B($v: Boolean = true) { elements { id @include(if: $v) } }";

        JsonNode response = post(query, nullFor("v"), "A");

        assertThat(response.path("errors").isMissingNode()).as(response.toString()).isTrue();
        assertThat(response.path("data").path("elements").size()).isEqualTo(200);
    }

    @Test
    void leavingTheVariableOutUsesItsDefault() throws Exception {
        JsonNode data = assertAllowed(
                "query($v: ID = \"wall-L1-001\", $show: Boolean = true) { element(id: $v) { id @include(if: $show) } }",
                Map.of());

        assertThat(data.path("element").path("id").stringValue()).isEqualTo("wall-L1-001");
    }

    @Test
    void aNullWhereNullIsAllowedWorksAsBefore() throws Exception {
        JsonNode data = assertAllowed("query($v: String) { elements(level: $v) { id } }", nullFor("v"));

        assertThat(data.path("elements").size()).isEqualTo(200);
    }

    @Test
    void aVariableDeclaredRequiredKeepsItsError() throws Exception {
        JsonNode response = post("query($v: Boolean!) { elements { id @include(if: $v) } }", nullFor("v"), null);

        assertThat(response.path("errors").toString()).contains("for NonNull type 'Boolean!'");
        assertNoData(response);
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "  null  ", "null\n"})
    void aNullBodyGets400(String body) throws Exception {
        assertThat(send(body).statusCode()).isEqualTo(400);
    }

    @Test
    void theServerKeepsServingAndTheLimitsStillApply() throws Exception {
        assertNullRejected("query($v: Boolean = true) { elements { id @include(if: $v) } }", "v");

        assertThat(assertAllowed("{ elements { id } }", Map.of()).path("elements").size()).isEqualTo(200);
        assertThat(post("{ elements { " + "id ".repeat(100) + "} }", Map.of(), null).path("errors").toString())
                .contains("fields which exceeds maximum allowed 100");
    }
}
