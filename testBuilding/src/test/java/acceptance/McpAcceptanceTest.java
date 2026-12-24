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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.graphql.ExecutionGraphQlService;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Acceptance test for specs/004-mcp-tools.md.
 * Human-owned: the agent must make it pass without changing it.
 */
@SpringBootTest(classes = TestBuildingApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class McpAcceptanceTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @LocalServerPort
    int port;

    @Autowired
    ExecutionGraphQlService graphQlService;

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

    private static List<String> strings(JsonNode array) {
        assertThat(array.isArray()).isTrue();
        return array.valueStream().map(JsonNode::stringValue).toList();
    }

    private static List<String> ids(JsonNode array) {
        assertThat(array.isArray()).isTrue();
        return array.valueStream().map(e -> e.path("id").stringValue()).toList();
    }

    private static boolean absent(JsonNode node) {
        return node.isMissingNode() || node.isNull();
    }

    private List<String> graphQlIds(String query) {
        return ExecutionGraphQlServiceTester.create(graphQlService)
                .document(query)
                .execute()
                .path("elements[*].id")
                .entityList(String.class)
                .get();
    }

    @Test
    void offersExactlyTheTwoReadOnlyTools() {
        List<Tool> tools = client.listTools().tools();

        assertThat(tools).extracting(Tool::name)
                .containsExactlyInAnyOrder("list_elements", "get_element");
        assertThat(tools).allSatisfy(tool -> {
            assertThat(tool.description()).isNotBlank();
            assertThat(tool.annotations().readOnlyHint()).isTrue();
            assertThat(tool.annotations().destructiveHint()).isFalse();
        });
    }

    @Test
    void descriptionsNameTheCategoriesAndLevels() {
        String described = JSON.writeValueAsString(client.listTools().tools());

        assertThat(described).contains("WALL", "DOOR", "WINDOW", "ROOM", "Level 1", "Level 2", "Level 3");
    }

    @Test
    void listWithNoArgumentsReturnsEveryElementInOrder() {
        assertThat(ids(json("list_elements", Map.of())))
                .hasSize(200)
                .containsExactlyElementsOf(graphQlIds("{ elements { id } }"));
    }

    @Test
    void listFiltersLikeTheElementsQuery() {
        assertThat(ids(json("list_elements", Map.of("category", "DOOR"))))
                .isNotEmpty()
                .containsExactlyElementsOf(graphQlIds("{ elements(category: DOOR) { id } }"));
        assertThat(ids(json("list_elements", Map.of("level", "Level 2"))))
                .isNotEmpty()
                .containsExactlyElementsOf(graphQlIds("{ elements(level: \"Level 2\") { id } }"));
        assertThat(ids(json("list_elements", Map.of("category", "WALL", "level", "Level 1"))))
                .isNotEmpty()
                .containsExactlyElementsOf(
                        graphQlIds("{ elements(category: WALL, level: \"Level 1\") { id } }"));
    }

    @Test
    void aNullArgumentIsTheSameAsLeavingItOut() {
        Map<String, Object> arguments = new HashMap<>();
        arguments.put("category", null);
        arguments.put("level", null);

        assertThat(ids(json("list_elements", arguments))).hasSize(200);
    }

    @Test
    void anUnknownLevelIsAnEmptyArray() {
        assertThat(ids(json("list_elements", Map.of("level", "Level 9")))).isEmpty();
    }

    @Test
    void getElementReturnsADoorWithItsHost() {
        JsonNode door = json("get_element", Map.of("id", "door-L2-003"));

        assertThat(door.path("id").stringValue()).isEqualTo("door-L2-003");
        assertThat(door.path("category").stringValue()).isEqualTo("DOOR");
        assertThat(door.path("level").stringValue()).isEqualTo("Level 2");
        assertThat(door.path("name").stringValue()).isNotBlank();
        assertThat(door.path("properties").isArray()).isTrue();
        assertThat(door.path("properties").valueStream()).allSatisfy(property -> {
            assertThat(property.path("name").stringValue()).isNotBlank();
            assertThat(property.path("value").isString()).isTrue();
        });
        assertThat(door.path("hostId").stringValue()).isEqualTo("wall-L2-001");
        assertThat(strings(door.path("hostedIds"))).isEmpty();
    }

    @Test
    void getElementReturnsAWallWithWhatItHolds() {
        JsonNode wall = json("get_element", Map.of("id", "wall-L2-001"));

        assertThat(absent(wall.path("hostId"))).isTrue();
        assertThat(strings(wall.path("hostedIds")))
                .contains("door-L2-003")
                .containsExactlyElementsOf(ExecutionGraphQlServiceTester.create(graphQlService)
                        .document("{ element(id: \"wall-L2-001\") { hosted { id } } }")
                        .execute()
                        .path("element.hosted[*].id")
                        .entityList(String.class)
                        .get());
    }

    @Test
    void anUnknownIdIsAToolErrorThatNamesIt() {
        CallToolResult result = call("get_element", Map.of("id", "door-L9-999"));

        assertThat(result.isError()).isTrue();
        assertThat(text(result)).contains("door-L9-999");
    }

    @Test
    void anUnknownCategoryIsAToolErrorAndTheServerKeepsServing() {
        assertThat(call("list_elements", Map.of("category", "ROOF")).isError()).isTrue();

        assertThat(ids(json("list_elements", Map.of()))).hasSize(200);
    }
}
