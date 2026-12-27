# 012 – MCP errors without internal details

## Goal
A bad MCP request gets a short JSON-RPC error that says what was wrong, and
nothing about the server's code.

## Today
Every error that answers a `POST /mcp` below returns a serialized Java
exception, including its stack trace. A body of `null` also answers `500`.

## Response
The body is exactly a JSON-RPC error, sent as `application/json`:

```json
{"jsonrpc":"2.0","id":null,"error":{"code":-32600,"message":"Invalid message format"}}
```

| `POST /mcp` | Status | `code` | `message` |
|---|---|---|---|
| No `Mcp-Session-Id` | `400` | `-32601` | `Session ID missing` |
| Unknown `Mcp-Session-Id` | `404` | `-32603` | `Session not found` |
| `Accept` without both `application/json` and `text/event-stream` | `400` | `-32601` | `Invalid Accept headers. Expected TEXT_EVENT_STREAM and APPLICATION_JSON` |
| Body empty, not JSON or not a JSON-RPC message | `400` | `-32600` | `Invalid message format` |
| Body is `null` | `400` | `-32600` | `Invalid message format` |

## Rules
- No response from `/mcp` contains a stack trace, a class name or a file name.
  This also covers errors that are not in the table.
- `Session not found` no longer repeats the id the caller sent.
- Apart from the `null` body, status codes and `code` values stay as they are.
- Successful responses, tool errors, `GET`, `DELETE`, the rejections of spec 011
  and the logs do not change.

## Acceptance test (I write this)
File: `testBuilding/src/test/java/acceptance/McpErrorAcceptanceTest.java`

It checks each row of the table.

## Unit tests the agent must add
- Each new class, including an error that is not in the table.

## Out of scope
- The plain-text and empty bodies of `GET` and `DELETE` errors
- Tool error texts and protocol errors sent inside a `200` response, such as an
  unknown tool or method
- `/graphql` error messages

## Open questions
None.
