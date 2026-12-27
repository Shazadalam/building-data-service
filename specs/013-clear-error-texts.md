# 013 – Every error says what to fix

## Goal
A person testing the service can tell from an error what was wrong with the
request and how to correct it.

## 1. `/graphql` requests
The body keeps `status`, `error` and `path`, and adds `message`, as in spec 011:

| Request | Status | `message` |
|---|---|---|
| Empty body | `400` | `Request body is empty` |
| Body that is not a JSON object, including `null` | `400` | `Request body is not a JSON object` |
| JSON object without a `query` string | `400` | `Request body has no "query" string` |
| `GET /graphql` | `405` | `Use POST for /graphql` |
| `Content-Type: text/plain` | `415` | `Content-Type must be application/json` |

A missing or wrong key still answers `401` first, and an oversized body `413`.

## 2. GraphQL query errors
These keep status `200`, `errors[].locations` and no data. Each `message` is
exactly:

| Mistake | `message` |
|---|---|
| A category that does not exist, written in the query or sent in a variable | `'ROOF' is not a category. Use WALL, DOOR, WINDOW or ROOM.` |
| A category written in quotes | `Write the category without quotes: WALL, DOOR, WINDOW or ROOM.` |
| A variable declared with `!` and left out of the request | `Variable 'i' was not provided` |

A variable declared with `!` and sent as `null` keeps the message it has today,
so the two cases differ.

## 3. MCP tool errors
The tool result keeps `isError: true` and returns no element data. Its text is
exactly:

| Call | Text |
|---|---|
| `get_element` with an unknown id | `No element with id 'nope'`, once |
| Required argument left out or `null` | `Missing argument 'id'` |
| Argument the tool does not have | `Unknown argument 'categry'` |
| Argument of the wrong type | `Argument 'id' must be a string` |
| Category that does not exist | `Argument 'category' must be one of WALL, DOOR, WINDOW, ROOM` |

A call with several mistakes lists each one, separated by `; `.

An unknown tool stays a JSON-RPC error with code `-32602`, and its `message`
becomes `Unknown tool: nope`, naming the tool that was called.

## Rules
- Which requests are accepted or rejected, and their status and error codes, do
  not change, except a `query` that is not a string, which becomes `400`.
- Messages show only the names and values in the examples above: the category,
  variable, argument, id or tool. No message contains a stack trace, a class
  name or text such as `EnumValue{`.
- Other errors keep the messages they have.
- Specs 001 to 012 still hold. `docs/manual-testing.md`, the Postman collection
  and `README.md` show the new messages.

## Acceptance test (I write this)
File: `testBuilding/src/test/java/acceptance/ClearErrorAcceptanceTest.java`

It checks each row of the three tables and the unknown tool.

## Unit tests the agent must add
- Each new class and each message. Existing unit tests that expect an old text
  may expect the new one.

## Out of scope
- A wrong path (`404`), and `GET` and `DELETE` errors on `/mcp`
- Empty results for an unknown id in GraphQL or a level that matches nothing
- Error messages in languages other than English

## Open questions
None.
