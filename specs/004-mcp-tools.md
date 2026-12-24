# 004 – MCP tools for building elements

## Goal
An AI agent connected over MCP can list building elements and look one up,
including which wall a door or window sits in.

## Transport
- Streamable HTTP at `/mcp`, on the same port as GraphQL
  (`spring.ai.mcp.server.protocol=STREAMABLE`).
- The deprecated SSE transport is no longer served.

## Tools
The server offers exactly these two tools. Both are read-only and say so
(`readOnlyHint` true, `destructiveHint` false).

| Tool | Arguments | Result |
|---|---|---|
| `list_elements` | `category` (optional), `level` (optional) | JSON array of elements |
| `get_element` | `id` (required) | one element |

The tool and argument descriptions must tell an agent the category values
(`WALL`, `DOOR`, `WINDOW`, `ROOM`) and the level names (`Level 1`, `Level 2`,
`Level 3`).

## Element shape
The result is JSON in the tool's text content.

```json
{
  "id": "door-L2-003",
  "category": "DOOR",
  "name": "...",
  "level": "Level 2",
  "properties": [ { "name": "...", "value": "..." } ],
  "hostId": "wall-L2-001",
  "hostedIds": []
}
```

- `hostId` is null or absent for walls and rooms.
- `hostedIds` is empty unless the element is a wall with doors or windows.

## Rules
- `list_elements` filters as the `elements` query does (spec 002): same
  matching, same order. A null argument is the same as leaving it out.
- An unknown level returns an empty array, not an error.
- A category outside the four values is a tool error.
- `get_element` with an unknown id is a tool error whose message contains the
  id.
- A tool error is a result with `isError` true. The server keeps serving
  later calls.
- GraphQL, `GET /version` and health behave as before.

## Acceptance test (I write this)
File: `testBuilding/src/test/java/acceptance/McpAcceptanceTest.java`

It starts the app on a random port and calls the tools with an MCP client.

## Unit tests the agent must add
- `hostedIds` for a wall with doors or windows, and for a wall with none.
- A null argument, and `category` and `level` together.

## Out of scope
- Writes, MCP resources and prompts
- Authentication (`/mcp` is as open as `/graphql`)
- Pagination, filtering by host or name
- Rooms and their bounding walls

## Open questions
None.
