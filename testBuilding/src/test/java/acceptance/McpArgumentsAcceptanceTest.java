package acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.building.data.services.testBuilding.TestBuildingApplication;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Acceptance test for specs/006-mcp-unknown-arguments.md.
 * Human-owned: the agent must make it pass without changing it.
 */
@SpringBootTest(classes = TestBuildingApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class McpArgumentsAcceptanceTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @LocalServerPort
    int port;

    McpSyncClient client;

    @BeforeEach
    void connect() {
        client = McpClient.sync(HttpClientStreamableHttpTransport.builder("http://localhost:" + port)
                        .endpoint("/mcp")
                        .build())
                .build();
        client.initialize();
    }

    @AfterEach
    void disconnect() {
        client.closeGracefully();
    }

    private CallToolResult call(String tool, Map<String, Object> arguments) {
        return client.callTool(CallToolRequest.builder(tool).arguments(arguments).build());
    }

    private static String text(CallToolResult result) {
        return ((TextContent) result.content().getFirst()).text();
    }

    private JsonNode json(String tool, Map<String, Object> arguments) {
        CallToolResult result = call(tool, arguments);
        assertThat(result.isError()).isNotEqualTo(Boolean.TRUE);
        return JSON.readTree(text(result));
    }

    /** A tool error that names every unknown argument and carries no element data. */
    private void assertRejected(String tool, Map<String, Object> arguments, String... unknown) {
        CallToolResult result = call(tool, arguments);

        assertThat(result.isError()).isTrue();
        assertThat(text(result)).contains(unknown);
        // Every element refers to a wall by id or is one, so any element data would show here.
        assertThat(result.toString()).doesNotContain("wall-L");
    }

    @Test
    void bothSchemasSayNoOtherArgumentsAreAllowed() {
        List<Tool> tools = client.listTools().tools();

        assertThat(tools).extracting(Tool::name)
                .containsExactlyInAnyOrder("list_elements", "get_element");
        assertThat(tools).allSatisfy(tool ->
                assertThat(tool.inputSchema().get("additionalProperties")).isEqualTo(Boolean.FALSE));
    }

    @Test
    void aMisspelledArgumentIsNamed() {
        assertRejected("list_elements", Map.of("categroy", "DOOR"), "categroy");
    }

    @Test
    void argumentNamesAreCaseSensitive() {
        assertRejected("list_elements", Map.of("Category", "DOOR"), "Category");
    }

    @Test
    void validArgumentsDoNotExcuseAnUnknownOne() {
        assertRejected("list_elements", Map.of("category", "DOOR", "colour", "red"), "colour");
        assertRejected("get_element", Map.of("id", "door-L2-003", "colour", "red"), "colour");
    }

    @Test
    void everyUnknownArgumentIsNamed() {
        assertRejected("list_elements", Map.of("colour", "red", "flavour", "mint"), "colour", "flavour");
    }

    @Test
    void theServerKeepsServingAfterARejection() {
        assertRejected("list_elements", Map.of("categroy", "DOOR"), "categroy");

        assertThat(json("list_elements", Map.of()).size()).isEqualTo(200);
    }

    @Test
    void declaredArgumentsBehaveAsBefore() {
        Map<String, Object> nulls = new HashMap<>();
        nulls.put("category", null);
        nulls.put("level", null);

        assertThat(json("list_elements", Map.of()).size()).isEqualTo(200);
        assertThat(json("list_elements", nulls).size()).isEqualTo(200);
        assertThat(json("list_elements", Map.of("category", "DOOR", "level", "Level 2")).valueStream())
                .isNotEmpty()
                .allSatisfy(element -> {
                    assertThat(element.path("category").stringValue()).isEqualTo("DOOR");
                    assertThat(element.path("level").stringValue()).isEqualTo("Level 2");
                });
        assertThat(json("get_element", Map.of("id", "door-L2-003")).path("id").stringValue())
                .isEqualTo("door-L2-003");
    }
}
