# 011 – Say why a request was rejected

## Goal
A person testing the service can tell from the response why a request was
rejected.

## Messages
A rejected request answers with a JSON body that keeps `status`, `error` and
`path`, and adds `message`:

| Case | Status | `message` |
|---|---|---|
| Key required, no `X-API-Key` header | `401` | `Missing X-API-Key header` |
| Key required, `X-API-Key` is not the key | `401` | `Invalid API key in X-API-Key header` |
| Key required, no `X-API-Key`, `Authorization` is a `Bearer` token | `401` | `Bearer tokens are not supported; send the API key in the X-API-Key header` |
| `/mcp` request with a disallowed `Origin`, preflight or not | `403` | `Origin not allowed; only localhost, 127.0.0.1 and [::1] may call /mcp` |
| `/graphql` body of 10,241 bytes or more | `413` | `Request body is larger than 10240 bytes` |

- The first three apply to `/graphql` and `/mcp` alike; `path` tells them apart.
- `Bearer` is matched without regard to case. A request that also sends
  `X-API-Key` is judged by that header alone.
- A message is fixed text. It never repeats anything the caller sent, such as a
  key, token or origin, and never includes a stack trace.

## Rules
- Which requests are accepted or rejected, and their status codes, do not
  change.
- CORS headers stay as in spec 010: an allowed local origin can read a `401`.
- Other error responses do not change.
- `docs/manual-testing.md`, the Postman collection and `README.md` show the new
  messages.

## Acceptance test (I write this)
File: `testBuilding/src/test/java/acceptance/ErrorMessageAcceptanceTest.java`

## Unit tests the agent must add
- Each message, in the tests of the filter that sends it.

## Out of scope
- MCP protocol errors (session, `Accept` header, malformed message), including
  the stack traces they return
- Malformed `/graphql` bodies (`400`), wrong method (`405`), wrong content type
  (`415`), unknown path (`404`)
- GraphQL and MCP tool error texts
- Bearer token support

## Open questions
None.
