# Manual testing

Run everything in Git Bash, from the repo root. Java 21 is needed.

## Start the app

With a key of printable ASCII characters (stop the app with Ctrl+C):

```bash
BUILDING_API_KEY=local-test-key ./testBuilding/gradlew -p testBuilding bootRun
```

Without a key, `/graphql` and `/mcp` are open and the log warns that
`BUILDING_API_KEY is not set`:

```bash
./testBuilding/gradlew -p testBuilding bootRun
```

## Set up a second terminal

The requests below assume the app was started with the key. Paste this first.
Without a key they work too, except the `401` checks.

```bash
BASE=http://localhost:8080
KEY=local-test-key

# gql '<query>' sends a GraphQL query. The query must not contain double quotes
# unless they are written as \".
gql() {
  curl -s "$BASE/graphql" -H "Content-Type: application/json" -H "X-API-Key: $KEY" \
    -d "{\"query\":\"$1\"}"
  echo
}
```

## Browser pages

No key is needed to open them.

```bash
for p in / /swagger-ui.html /graphiql /openapi.json; do curl -s -L -o /dev/null -w "$p %{http_code}\n" "$BASE$p"; done
```
Expected: `200` four times. In a browser, open `http://localhost:8080` and
follow the two links.

## Health and version

No key is needed.

```bash
curl -s "$BASE/actuator/health"; echo
```
Expected: `"status":"UP"`.

```bash
curl -s "$BASE/version"; echo
```
Expected: JSON with the application version.

## GraphQL

```bash
gql '{ elements { id category level } }'
```
Expected: 200 elements, starting with `wall-L1-001`.

```bash
gql '{ element(id: \"door-L2-003\") { id category name level properties { name value } host { id } } }'
```
Expected: a `DOOR` on `Level 2`, `width_mm` 900, host `wall-L2-001`.

```bash
gql '{ element(id: \"no-such-id\") { id } }'
```
Expected: `{"data":{"element":null}}`.

```bash
gql '{ elements(category: DOOR) { id } }'
gql '{ elements(level: \"Level 3\") { id } }'
gql '{ elements(category: ROOM, level: \"Level 3\") { id } }'
```
Expected: 42 doors; the Level 3 elements; 12 rooms.

```bash
gql '{ element(id: \"wall-L1-001\") { hosted { id } } }'
```
Expected: the windows and doors in the wall, including `window-L1-001`.

## Rooms and walls

```bash
gql '{ element(id: \"room-L3-010\") { name walls { id } } }'
```
Expected: `wall-L3-001` to `wall-L3-004`.

```bash
gql '{ element(id: \"wall-L3-001\") { rooms { id name } } }'
```
Expected: includes `room-L3-010`.

## Schema introspection

```bash
gql '{ __schema { types { name fields { name type { name ofType { name ofType { name ofType { name } } } } } } } }'
```
Expected: the schema, including `Element`, with no depth error. A GraphQL tool
pointed at `/graphql` with the `X-API-Key` header can also load the schema.

## MCP

Open a session:

```bash
mcp() {
  curl -s "$BASE/mcp" -H "Content-Type: application/json" \
    -H "Accept: application/json, text/event-stream" -H "X-API-Key: $KEY" \
    ${SESSION:+-H "Mcp-Session-Id: $SESSION"} "$@"
  echo
}

SESSION=
SESSION=$(mcp -D - -o /dev/null -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"manual","version":"1"}}}' | tr -d '\r' | awk 'tolower($1)=="mcp-session-id:"{print $2}')
echo "session: $SESSION"
mcp -d '{"jsonrpc":"2.0","method":"notifications/initialized"}'
```
Expected: a session id.

```bash
mcp -d '{"jsonrpc":"2.0","id":2,"method":"tools/list"}'
```
Expected: two tools, `list_elements` and `get_element`.

```bash
mcp -d '{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"list_elements","arguments":{"category":"ROOM","level":"Level 3"}}}'
```
Expected: 12 rooms, each with `wallIds`.

```bash
mcp -d '{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"get_element","arguments":{"id":"wall-L3-001"}}}'
```
Expected: the wall, with `room-L3-010` in `roomIds`.

```bash
mcp -d '{"jsonrpc":"2.0","id":5,"method":"tools/call","params":{"name":"list_elements","arguments":{"categroy":"DOOR"}}}'
mcp -d '{"jsonrpc":"2.0","id":6,"method":"tools/call","params":{"name":"get_element","arguments":{"id":"no-such-id"}}}'
```
Expected: two results with `"isError":true`, with the texts
`Unknown argument 'categroy'` and `No element with id 'no-such-id'`.

```bash
mcp -d '{"jsonrpc":"2.0","id":7,"method":"tools/call","params":{"name":"get_element","arguments":{}}}'
mcp -d '{"jsonrpc":"2.0","id":8,"method":"tools/call","params":{"name":"list_elements","arguments":{"category":"ROOF","level":3}}}'
mcp -d '{"jsonrpc":"2.0","id":9,"method":"tools/call","params":{"name":"nope","arguments":{}}}'
```
Expected: `Missing argument 'id'`; then `Argument 'category' must be one of WALL,
DOOR, WINDOW, ROOM` and `Argument 'level' must be a string`, separated by `; `;
then a JSON-RPC error `-32602` with `Unknown tool: nope`.

## Rejections

Each command ending in `-w` prints the body, then the status code.

No key, then a wrong key. Expected: `401` twice, with `Missing X-API-Key header`
and `Invalid API key in X-API-Key header`.

```bash
curl -s -w "\n%{http_code}\n" "$BASE/graphql" -H "Content-Type: application/json" -d '{"query":"{ elements { id } }"}'
curl -s -w "\n%{http_code}\n" "$BASE/mcp" -H "X-API-Key: wrong" -H "Content-Type: application/json" -d '{}'
```

A bearer token instead of the key. Expected: `401` with `Bearer tokens are not
supported; send the API key in the X-API-Key header`.

```bash
curl -s -w "\n%{http_code}\n" "$BASE/graphql" -H "Authorization: Bearer $KEY" -H "Content-Type: application/json" -d '{"query":"{ elements { id } }"}'
```

A foreign origin on MCP. Expected: `403` with `Origin not allowed; only
localhost, 127.0.0.1 and [::1] may call /mcp`.

```bash
curl -s -w "\n%{http_code}\n" "$BASE/mcp" -H "Origin: http://test.example" -H "X-API-Key: $KEY" -H "Content-Type: application/json" -d '{}'
```

A browser preflight from a local page. Expected: `200` with
`Access-Control-Allow-Origin: http://localhost:3000`.

```bash
curl -s -i -X OPTIONS "$BASE/mcp" -H "Origin: http://localhost:3000" -H "Access-Control-Request-Method: POST" -H "Access-Control-Request-Headers: x-api-key"
```

Bad MCP requests: no session, an unknown session, then a broken body. Expected:
`400`, `404` and `400`, each with a body like
`{"jsonrpc":"2.0","id":null,"error":{"code":-32601,"message":"Session ID missing"}}`.
The other two messages are `Session not found` and `Invalid message format`.

```bash
curl -s -w "\n%{http_code}\n" "$BASE/mcp" -H "X-API-Key: $KEY" -H "Content-Type: application/json" -H "Accept: application/json, text/event-stream" -d '{"jsonrpc":"2.0","id":2,"method":"tools/list"}'
curl -s -w "\n%{http_code}\n" "$BASE/mcp" -H "X-API-Key: $KEY" -H "Content-Type: application/json" -H "Accept: application/json, text/event-stream" -H "Mcp-Session-Id: unknown" -d '{"jsonrpc":"2.0","id":2,"method":"tools/list"}'
curl -s -w "\n%{http_code}\n" "$BASE/mcp" -H "X-API-Key: $KEY" -H "Content-Type: application/json" -H "Accept: application/json, text/event-stream" -d '{'
```

A `/graphql` request that cannot be read. Expected: `400`, `400`, `400`, `405`
and `415`, with `Request body is empty`, `Request body is not a JSON object`,
`Request body has no "query" string`, `Use POST for /graphql` and
`Content-Type must be application/json`.

```bash
curl -s -w "\n%{http_code}\n" "$BASE/graphql" -H "X-API-Key: $KEY" -H "Content-Type: application/json" -d ''
curl -s -w "\n%{http_code}\n" "$BASE/graphql" -H "X-API-Key: $KEY" -H "Content-Type: application/json" -d '[]'
curl -s -w "\n%{http_code}\n" "$BASE/graphql" -H "X-API-Key: $KEY" -H "Content-Type: application/json" -d '{"q":"x"}'
curl -s -w "\n%{http_code}\n" "$BASE/graphql" -H "X-API-Key: $KEY"
curl -s -w "\n%{http_code}\n" "$BASE/graphql" -H "X-API-Key: $KEY" -H "Content-Type: text/plain" -d '{ elements { id } }'
```

A wrong category, a category in quotes, and a variable left out. Expected:
`'ROOF' is not a category. Use WALL, DOOR, WINDOW or ROOM.`, `Write the category
without quotes: WALL, DOOR, WINDOW or ROOM.` and `Variable 'i' was not provided`.

```bash
gql '{ elements(category: ROOF) { id } }'
gql '{ elements(category: \"WALL\") { id } }'
gql 'query($i: ID!) { element(id: $i) { id } }'
```

A request body over 10,240 bytes. Expected: `413` with `Request body is larger
than 10240 bytes`.

```bash
printf '{"query":"%11000s"}' x | curl -s -w "\n%{http_code}\n" "$BASE/graphql" -H "Content-Type: application/json" -H "X-API-Key: $KEY" --data-binary @-
```

Too deep. Expected: an error containing `exceeds maximum allowed depth 6`.

```bash
gql '{ elements { host { hosted { host { hosted { host { id } } } } } } }'
```

Too wide. Expected: an error containing
`fields which exceeds maximum allowed 100`.

```bash
gql "{ elements { $(for i in $(seq 100); do printf 'a%s: id ' "$i"; done)} }"
```

An alias over 128 characters. Expected: an error about the alias.

```bash
gql "{ elements { $(printf 'a%.0s' $(seq 129)): id } }"
```

A subscription. Expected: `Subscriptions are not supported`.

```bash
gql 'subscription { elements { id } }'
```

A `null` where a value is required. Expected: `Variable 'v' must not be null`.

```bash
curl -s "$BASE/graphql" -H "Content-Type: application/json" -H "X-API-Key: $KEY" -d '{"query":"query($v: Boolean = true) { elements @include(if: $v) { id } }","variables":{"v":null}}'; echo
```
