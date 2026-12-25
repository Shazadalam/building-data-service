# 005 – Check the Origin header on /mcp

## Goal
A web page from another site cannot use a person's browser to call the MCP
tools, including through DNS rebinding.

## Who may call `/mcp`
| `Origin` header | Result |
|---|---|
| absent (MCP clients that are not browsers) | served |
| `http` or `https` on `localhost`, `127.0.0.1` or `[::1]`, with or without a port | served |
| anything else, including `null` and an empty value | `403` |

## Rules
- The check applies to every method the MCP transport serves on `/mcp`: GET, POST
  and DELETE.
- The host must match exactly. `http://localhost.evil.example` and
  `http://evil.example/localhost` are rejected.
- A rejected request runs no tool and creates no session.
- Tools, results and errors behave as in spec 004 for served requests.
- `/graphql`, `GET /version` and health behave as before, with or without an
  `Origin` header.

## Acceptance test (I write this)
File: `testBuilding/src/test/java/acceptance/McpOriginAcceptanceTest.java`

It starts the app on a random port and sends HTTP requests with different
`Origin` headers.

## Unit tests the agent must add
- Each local host, with and without a port, is allowed.
- Look-alike origins are rejected.

## Out of scope
- Authentication
- Configuring extra allowed origins (browser clients on other sites are blocked)
- Checking the `Host` header
- `Origin` checks or CORS on other endpoints

## Open questions
None.
