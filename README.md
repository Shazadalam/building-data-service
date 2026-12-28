# building-data-service

A read-only service over a made-up building model: walls, doors, windows and
rooms on three levels. It offers the same data through a GraphQL API and an MCP
server for AI agents, and was built one spec at a time (see [`specs/`](specs/)).

Java 21, Spring Boot 4, Spring for GraphQL, Spring AI (MCP server), Gradle.

## Contents

- [Quick start](#quick-start)
- [Authentication](#authentication)
- [Endpoints](#endpoints)
- [Data](#data)
- [GraphQL API](#graphql-api)
- [MCP server](#mcp-server)
- [Testing in the browser](#testing-in-the-browser)
- [Testing with Postman](#testing-with-postman)
- [Scenarios handled](#scenarios-handled)
- [Build and test](#build-and-test)
- [Project layout and workflow](#project-layout-and-workflow)
- [Specs](#specs)
- [Agent, hooks and guardrails](#agent-hooks-and-guardrails)

## Quick start

You need Java 21 (`JAVA_HOME` pointing to it). Gradle comes with the repo. Run
all commands from the repo root.

Git Bash, macOS or Linux:

```bash
BUILDING_API_KEY=local-test-key ./testBuilding/gradlew -p testBuilding bootRun
```

PowerShell:

```powershell
$env:BUILDING_API_KEY = "local-test-key"
.\testBuilding\gradlew.bat -p testBuilding bootRun
```

The service listens on `http://localhost:8080`. Stop it with Ctrl+C.

Check it from a second terminal:

```bash
curl http://localhost:8080/actuator/health
curl http://localhost:8080/graphql \
  -H "Content-Type: application/json" -H "X-API-Key: local-test-key" \
  -d '{"query":"{ element(id: \"room-L3-010\") { name walls { id } } }"}'
```

Open `http://localhost:8080` in a browser for the homepage, with links to Swagger
UI and GraphiQL; see [Testing in the browser](#testing-in-the-browser).

To run the packaged jar, or use another port:

```bash
./testBuilding/gradlew -p testBuilding bootJar
BUILDING_API_KEY=local-test-key java -jar testBuilding/build/libs/testBuilding-0.0.1-SNAPSHOT.jar --server.port=9090
```

## Authentication

| Setting | Effect |
|---|---|
| `BUILDING_API_KEY` (or property `building.api-key`) set | `/graphql` and `/mcp` need the header `X-API-Key: <key>`; otherwise `401` |
| Unset or blank | Both are **open to anyone who can reach them**; startup logs a warning |

- Use printable ASCII characters; other keys stop startup. To generate one:
  `openssl rand -hex 32`.
- Health, `/version` and CORS preflight requests never need the key.
- There are no users, roles or bearer tokens. An `Authorization` header does not
  give access.
- A request rejected for its key, origin or body size says why in `message`:

| Status | `message` |
|---|---|
| `401` | `Missing X-API-Key header` |
| `401` | `Invalid API key in X-API-Key header` |
| `401` | `Bearer tokens are not supported; send the API key in the X-API-Key header` |
| `403` | `Origin not allowed; only localhost, 127.0.0.1 and [::1] may call /mcp` |
| `413` | `Request body is larger than 10240 bytes` |

- The service does not provide TLS. Put it behind HTTPS before sending a key
  over a network.

## Endpoints

| Endpoint | Method | Key | Purpose |
|---|---|---|---|
| `/graphql` | POST | yes | GraphQL API |
| `/mcp` | GET, POST, DELETE | yes | MCP server (Streamable HTTP) |
| `/version` | GET | no | Application name and version |
| `/actuator/health` | GET | no | Health |

## Data

200 elements are read at startup from
[`data/elements.json`](testBuilding/src/main/resources/data/elements.json) and
kept in memory. There is no database and nothing can be written.

| Category | Count | Links |
|---|---|---|
| `WALL` | 72 | holds doors and windows; bounds up to 2 rooms |
| `DOOR` | 42 | sits in one wall |
| `WINDOW` | 48 | sits in one wall |
| `ROOM` | 38 | has 1 to 6 walls |

- Levels: `Level 1`, `Level 2`, `Level 3`.
- Ids look like `wall-L1-001`, `door-L2-003`, `window-L1-001`, `room-L3-010`.
- Linked elements are always on the same level.
- Invalid data (for example a duplicate id, a missing field or a broken link)
  stops startup with a message naming the element.

## GraphQL API

Schema:
[`schema.graphqls`](testBuilding/src/main/resources/graphql/schema.graphqls).

```graphql
type Query {
  elements(category: Category, level: String): [Element!]!
  element(id: ID!): Element        # null when not found
}

type Element {
  id: ID!
  category: Category!
  name: String!
  level: String!
  properties: [Property!]!         # sorted by name
  host: Element                    # the wall a door or window sits in
  hosted: [Element!]!              # the doors and windows in a wall
  walls: [Element!]!               # the walls of a room
  rooms: [Element!]!               # the rooms a wall bounds
}

enum Category { WALL DOOR WINDOW ROOM }

type Property { name: String! value: String! }
```

Example queries:

```graphql
# Everything
{ elements { id category level } }

# One element with its properties and host wall
{ element(id: "door-L2-003") { name properties { name value } host { id } } }

# Filters, alone or together
{ elements(category: ROOM, level: "Level 3") { id name } }

# Links
{ element(id: "wall-L1-001") { hosted { id category } } }
{ element(id: "room-L3-010") { walls { id rooms { id } } } }
```

Limits:

| Limit | Value |
|---|---|
| Query depth | 6 |
| Fields selected, counting every alias and fragment use | 100 |
| Alias length | 128 characters |
| Request body | 10,240 bytes |

Queries that only read the schema (`__schema`, `__type`) are not subject to the
depth and width limits, so GraphQL tools can load it.

## MCP server

Streamable HTTP at `http://localhost:8080/mcp`. Two read-only tools:

| Tool | Arguments | Result |
|---|---|---|
| `list_elements` | `category` (optional: `WALL`, `DOOR`, `WINDOW`, `ROOM`), `level` (optional: `Level 1` to `Level 3`) | JSON array of elements |
| `get_element` | `id` (required) | One element |

Each element has `id`, `category`, `name`, `level`, `properties`, `hostId`,
`hostedIds`, `wallIds` and `roomIds`.

- An unknown level gives an empty array.
- An unknown id, an unknown category or an undeclared argument gives a tool
  error (`isError: true`).

To connect Claude Code to a running service:

```bash
claude mcp add --transport http building http://localhost:8080/mcp --header "X-API-Key: local-test-key"
```

By hand, open a session first and take `Mcp-Session-Id` from the response
headers:

```bash
curl -i http://localhost:8080/mcp \
  -H "Content-Type: application/json" -H "Accept: application/json, text/event-stream" \
  -H "X-API-Key: local-test-key" \
  -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"manual","version":"1"}}}'
```

Then send `notifications/initialized` and `tools/call` with that header. The
full sequence is in the [manual testing guide](docs/manual-testing.md#mcp).

## Testing in the browser

Start the service and open <http://localhost:8080>. These pages need no key;
calls to `/graphql` and `/mcp` made from them do.

| Page | What it does |
|---|---|
| `/` | What the service is, with links to the two tools |
| `/swagger-ui.html` | Every endpoint with example requests, from `/openapi.json` |
| `/graphiql` | GraphQL editor with schema completion |

- **Swagger UI:** press **Authorize** and enter your key. For MCP, run
  `initialize`, copy the `Mcp-Session-Id` response header into that field of the
  later calls, then run the other examples in order. MCP calls work on
  `localhost`; the origin rule rejects other host names.
- **GraphiQL:** add `{"X-API-Key": "local-test-key"}` in the **Headers** editor,
  with your own key, then reload the page so that it can read the schema. GraphiQL
  keeps that header in the browser's local storage; remove it there on a shared
  computer. The page loads its scripts from `esm.sh`, so it needs internet
  access.

## Testing with Postman

1. Start the service as in [Quick start](#quick-start).
2. In Postman choose **Import** and select
   [`docs/building-data-service.postman_collection.json`](docs/building-data-service.postman_collection.json).
3. If you used another key or port, change the collection variables `apiKey`
   and `baseUrl`.
4. Run a request, or the whole collection with **Run**. Each request checks its
   own result.

Run the **MCP** folder in order: "Open session" saves the `sessionId` the other
requests use.

| Folder | Covers |
|---|---|
| Health and version | The open endpoints and browser pages |
| GraphQL | Queries, filters, links, schema introspection |
| MCP | Session, both tools, tool errors |
| Authentication and origin | Missing and wrong key, bearer token, foreign origin, preflight |
| Limits and errors | Size, depth, width, alias, subscription, `null`, unknown field, unreadable requests, wrong category, missing variable |

From the command line, with Node.js installed:

```bash
npx newman@6 run docs/building-data-service.postman_collection.json
```

For curl instead of Postman, see [`docs/manual-testing.md`](docs/manual-testing.md).

## Scenarios handled

### Access

| Scenario | Result |
|---|---|
| Missing or wrong key on `/graphql` or `/mcp` | `401`; `message` says which, or that bearer tokens are not supported |
| `/mcp` request with no `Origin` (not a browser) | Served |
| `/mcp` from `localhost`, `127.0.0.1` or `[::1]`, any port | Served, with CORS headers |
| `/mcp` from any other origin, including `null` | `403` with a `message` |

### Requests

| Scenario | Result |
|---|---|
| Unknown element id | GraphQL: `null`. MCP: tool error |
| Filter that matches nothing | Empty list |
| Body over 10,240 bytes | `413` with a `message` |
| Empty body, or one that is not a JSON object | `400`; `message` says which |
| No `query` string | `400`, `Request body has no "query" string` |
| `GET /graphql`, or a `Content-Type` that is not JSON | `405` or `415` with a `message` |
| Category that does not exist, or one in quotes | GraphQL error listing the categories |
| Variable declared with `!` and left out | GraphQL error `Variable 'i' was not provided` |
| Missing, unknown or wrong MCP argument | Tool error naming each one |
| Unknown MCP tool | JSON-RPC error `Unknown tool: nope`, naming it |
| Query too deep, too wide or with too long an alias | GraphQL error, no data |
| `null` where a value is required | GraphQL error naming it |
| Subscription | GraphQL error `Subscriptions are not supported` |
| Bad MCP request: no or unknown session, wrong `Accept`, invalid body | Plain JSON-RPC error, no stack trace |

### Operation

| Scenario | Result |
|---|---|
| Invalid data file | Startup stops, naming the element |
| Line breaks or control characters in text from a caller | Removed from log messages, so they cannot forge log lines |

## Build and test

```bash
# Full check (compile and all tests)
./testBuilding/gradlew -p testBuilding build

# One test class
./testBuilding/gradlew -p testBuilding test --tests 'com.building.data.services.testBuilding.VersionControllerTests'

# Smoke test: starts the jar on port 8081 and checks health
./testBuilding/gradlew -p testBuilding bootJar && bash .github/smoke.sh
```

CI runs the full check on every pull request. On `main` it also runs the smoke
test and tags a release `v0.1.<run number>`.

## Project layout and workflow

```
specs/                 one file per feature, 001 to 014
docs/                  workflow, manual testing guide, Postman collection
testBuilding/
  src/main/java/.../testBuilding/
    access/            API key, origin and CORS
    elements/          data loading, GraphQL resolvers, MCP tools, query limits
    graphql/           request and query checks
    mcp/               origin rule and tool argument checks
    logging/           single-line log messages
  src/main/resources/  data, GraphQL schema, configuration
  src/test/java/
    acceptance/        acceptance tests, one per feature
```

Work follows [`docs/workflow.md`](docs/workflow.md): one spec, one branch, one
pull request. `.claude/`, `.github/`, `CLAUDE.md`, `docs/workflow.md` and the
acceptance tests are owner-only; CI blocks changes to them unless the pull
request has the `human-owned-change` label.

## Specs

Each spec states a goal, rules and what is out of scope. Specs record the
behaviour at the time they were written; later ones change some of it.

| Spec | What it added | Acceptance test |
|---|---|---|
| [001 Load](specs/001-load.md) | Loads 200 elements from a JSON file; `elements` and `element(id)` in GraphQL; bad data stops startup | `LoadAcceptanceTest` |
| [002 Filter](specs/002-filter.md) | Filters `elements` by `category`, `level` or both | `FilterAcceptanceTest` |
| [003 Links](specs/003-links.md) | Doors and windows name their `host` wall; walls list what they hold; query depth limit of 6 | `LinksAcceptanceTest` |
| [004 MCP tools](specs/004-mcp-tools.md) | MCP server with `list_elements` and `get_element` | `McpAcceptanceTest` |
| [005 MCP origin](specs/005-mcp-origin.md) | `403` for web pages from non-local origins on `/mcp` | `McpOriginAcceptanceTest` |
| [006 MCP arguments](specs/006-mcp-unknown-arguments.md) | Misspelled tool arguments are errors instead of being ignored | `McpArgumentsAcceptanceTest` |
| [007 Query width](specs/007-graphql-query-width.md) | Limit of 100 fields per query; fragments can no longer get past the depth limit | `QueryWidthAcceptanceTest` |
| [008 Request size](specs/008-graphql-request-size.md) | `413` over 10,240 bytes; aliases limited to 128 characters | `RequestSizeAcceptanceTest` |
| [009 Null errors](specs/009-graphql-null-errors.md) | A misplaced `null` gives a clear error instead of a server error | `NullValueAcceptanceTest` |
| [010 Manual testing readiness](specs/010-ready-for-manual-testing.md) | Rooms and walls, API key, CORS, schema introspection, subscriptions refused, safe log lines, manual testing guide | `ReadinessAcceptanceTest` |
| [011 Error messages](specs/011-clear-error-messages.md) | `401`, `403` and `413` say why | `ErrorMessageAcceptanceTest` |
| [012 MCP error bodies](specs/012-mcp-error-bodies.md) | MCP errors without stack traces; a `null` body is `400` | `McpErrorAcceptanceTest` |
| [013 Clear error texts](specs/013-clear-error-texts.md) | Every error says what to fix | `ClearErrorAcceptanceTest` |
| [014 Homepage](specs/014-homepage.md) | Homepage, Swagger UI and GraphiQL | `HomepageAcceptanceTest` |

## Agent, hooks and guardrails

This repo is built with Claude Code. These files limit what the coding agent can
do; the application does not use them.

| File | What it does |
|---|---|
| [`CLAUDE.md`](CLAUDE.md) | Project instructions the agent reads: commands and rules |
| [`docs/workflow.md`](docs/workflow.md) | The steps from spec to release, and where the agent must stop and wait |
| [`.claude/settings.json`](.claude/settings.json) | Permissions and hook registration |
| [`.claude/agents/reviewer.md`](.claude/agents/reviewer.md) | The reviewer agent |
| [`.claude/hooks/guard.sh`](.claude/hooks/guard.sh) | Hook that checks each shell command before it runs |
| [`.claude/hooks/guard-test.sh`](.claude/hooks/guard-test.sh) | Tests for the guard |
| [`.github/workflows/ci.yml`](.github/workflows/ci.yml) | Checks on GitHub |
| [`.github/smoke.sh`](.github/smoke.sh) | Starts the jar and waits up to 60 seconds for health to be `UP` |

### Permissions

- File edits are accepted without asking, and bypassing permissions is disabled.
- Gradle, `git add`, `git commit` and `git switch` run without asking.
- `git push` and `gh pr create` always ask.
- Merging pull requests, `gh api`, reading `.env` and editing owner-only files
  are denied.

### Reviewer agent

Runs before a pull request, with no knowledge of how the code was written. It
compares `git diff main...HEAD` with the spec and reports unmet items, weak
tests, missing error handling, security problems and changes outside the spec.
It is instructed not to edit files.

### Guard hook

`guard.sh` runs before every Bash command the agent issues (a `PreToolUse`
hook). It blocks:

- merging pull requests, `gh api`, and adding the `human-owned-change` label
- force pushes, pushes to `main` and `git --no-verify`
- skipping tests in Gradle
- writing to, moving or deleting owner-only files

A blocked command is logged to `evidence/blocked.tsv`, which is not committed.
The hook needs `jq`; without it every command is blocked. It matches command
text for the Bash tool only, so it catches mistakes but is not a security
sandbox. To test it:

```bash
bash .claude/hooks/guard-test.sh
```

### CI jobs

| Job | Runs on | What it does |
|---|---|---|
| `build` | pull requests, `main` | Full check |
| `human-owned-files` | pull requests | Fails if owner-only files changed without the `human-owned-change` label |
| `smoke` | `main` | Builds the jar, runs the smoke test and tags the release |
