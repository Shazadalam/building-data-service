# 010 – Close the known gaps, ready for manual testing

## Goal
The known gaps are closed, and a person can start the service and try every
feature by hand from a written guide.

## 1. API key
- The key is the property `building.api-key` (environment variable
  `BUILDING_API_KEY`).
- When it is set, every request to `/graphql` and `/mcp` must send it in the
  `X-API-Key` header. A missing or wrong key answers `401`: nothing is fetched,
  no tool runs and no session is created.
- When it is unset or blank, no key is required and startup logs a warning
  that names `BUILDING_API_KEY`. The tests for specs 001 to 009 run this way.
- Health, `GET /version` and CORS preflight requests never need the key.
- The key never appears in a response or a log.
- A disallowed `Origin` on `/mcp` still answers `403`, with or without the key.

## 2. CORS on /mcp
- A preflight from an origin that spec 005 allows succeeds. It allows GET, POST
  and DELETE, and the headers `Content-Type`, `Accept`, `X-API-Key`,
  `Mcp-Session-Id`, `Mcp-Protocol-Version` and `Last-Event-ID`.
- Responses to an allowed origin name that origin in
  `Access-Control-Allow-Origin` and expose `Mcp-Session-Id`. This includes
  `401`.
- A preflight from any other origin answers `403`.
- No CORS headers are added to other endpoints.

## 3. Rooms and walls
Data:
- In `elements.json`, every ROOM gets `wallIds`: 1 to 6 different walls on the
  same level. A wall bounds at most 2 rooms. Other elements have no `wallIds`.
- `room-L3-010` has exactly `wall-L3-001`, `wall-L3-002`, `wall-L3-003` and
  `wall-L3-004`.
- Bad data stops startup with a message naming the element: a room with no
  walls or more than 6, a repeated id, an id that does not exist, is not a wall
  or is on another level, a wall in more than 2 rooms, or a non-room that has
  `wallIds`.

GraphQL:
```graphql
type Element {
  # existing fields, then:
  walls: [Element!]!       # empty unless a room
  rooms: [Element!]!       # empty unless a wall that bounds rooms
}
```
Both keep the order of the `elements` query.

MCP: each element also has `wallIds` and `roomIds`, arrays that are empty when
they do not apply.

The depth, width and request size limits do not change.

## 4. Schema introspection
- A query whose root fields are only `__schema` and `__type` is not subject to
  the depth or width limits, so GraphQL tools can read the schema.
- graphql-java's own introspection checks stay on.
- A query that also selects data, or `__typename` at the root, is limited as
  before.

## 5. Errors
- A document that contains a subscription returns a GraphQL error containing
  `Subscriptions are not supported`, with no data. Never a `500`.
- `includeDeprecated: null` in introspection returns an error naming the
  variable, as in spec 009, not `INTERNAL_ERROR`.

## 6. Logs
- Text sent by a caller to `/graphql` or `/mcp` cannot start a new line in the
  app's log.

## 7. Manual testing guide
`docs/manual-testing.md` says how to start the app with and without a key, and
gives a copyable request and its expected result for: health, version, each
GraphQL query and filter, rooms and walls, each MCP tool, and each rejection
(`401`, `403`, `413`, depth, width). The commands work in Git Bash on Windows.

## Rules
- The behaviour of specs 001 to 009 stays, except where this spec changes it.
- The build's tests pass whether or not `BUILDING_API_KEY` is set in the shell.

## Acceptance test (I write this)
File: `testBuilding/src/test/java/acceptance/ReadinessAcceptanceTest.java`

It starts the app with and without a key and checks sections 1 to 6.

## Unit tests the agent must add
- Each new class, and each bad-data rule with the element id in the message.
- Existing unit tests may be given the new element fields, such as walls for a
  room.
- `QueryLimitsTests.introspectionFieldsCount` expects the old behaviour. Its
  query changes to one that selects data too, and still expects the same
  101-field error. No other assertion may be removed or loosened.

## Out of scope
- Users, roles, more than one key, key rotation, TLS, rate limiting
- CORS on `/graphql`
- Unknown MCP arguments whose value is null (see spec 006)
- CI changes (coverage, security scans, a deeper smoke test): human-owned

## Open questions
None.
