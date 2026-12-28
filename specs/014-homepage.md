# 014 – Homepage and browser testing

## Goal
Opening `http://localhost:8080` shows what the service is and lets a person try
its APIs in the browser.

## 1. Homepage, `GET /`
An HTML page instead of the Whitelabel Error Page. It shows, taken from
`README.md`:

- the name `building-data-service` and its short description
- the endpoints: `/graphql`, `/mcp`, `/version`, `/actuator/health`
- how to send the key (`X-API-Key` header), with no key value, not even an example

It links to Swagger UI (`/swagger-ui.html`) and GraphiQL (`/graphiql`).

## 2. Swagger UI, `GET /swagger-ui.html`
It reads an OpenAPI description at `GET /openapi.json`, which covers:

| Operation | Examples to run |
|---|---|
| `GET /version`, `GET /actuator/health` | none needed |
| `POST /graphql` | all elements, one element by id, filter by category and level |
| `POST /mcp` | `initialize`, `notifications/initialized`, `tools/list`, one call of each tool |
| `DELETE /mcp` | close the session |

The key is entered once with **Authorize**. For MCP, the person copies the
`Mcp-Session-Id` response header of `initialize` into the later calls.

## 3. GraphiQL, `GET /graphiql`
The GraphQL editor that comes with Spring for GraphQL, with schema completion.
The key is entered in its headers editor.

## Rules
- The homepage, Swagger UI, GraphiQL and `/openapi.json` need no key.
  `/graphql` and `/mcp` still need it, with the answers they give today.
- No page or description contains the configured key.
- Any other unknown path still answers `404`.
- Specs 001 to 013 still hold. `README.md`, `docs/manual-testing.md` and the
  Postman collection mention the new pages.

## Acceptance test (I write this)
File: `testBuilding/src/test/java/acceptance/HomepageAcceptanceTest.java`

With a key configured, it checks that the homepage, Swagger UI, GraphiQL and
`/openapi.json` answer `200` without it (following redirects), that the homepage
has the content above, and that the description lists each operation.

## Unit tests the agent must add
- Each new class. The example requests in the description are sent to the
  running service and succeed.

## Out of scope
- Styling beyond a plain readable page
- Using GraphiQL or Swagger UI without internet access, if their scripts come
  from a public site
- A separate MCP testing tool
- Turning the pages off in some environments

## Open questions
None.
