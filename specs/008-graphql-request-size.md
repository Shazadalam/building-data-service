# 008 – Limit the size of GraphQL requests

## Goal
A small request cannot get back a huge response by padding a query with very
long alias names.

## The problem
The limits from spec 007 count fields, not the length of their names. An alias
is repeated in the response once for every element, so a request of about 1 MB
can get back about 200 MB.

## Who may call `/graphql`
The same callers as before. This spec only rejects requests that are too big.

## The limit
- A request body of up to 10,240 bytes is accepted.
- A body of 10,241 bytes or more is rejected with status `413`.

## Rules
- The whole body counts, however it is filled: query, variables, operation name,
  extensions or whitespace.
- The limit counts bytes, not characters.
- It applies when the request has no `Content-Length` header (chunked).
- A rejected request fetches no data.
- The server keeps serving later requests.
- The limits from spec 007 still apply to requests within the size limit.
- A query within all the limits that uses long aliases gets a response under
  5 MB.
- The queries in specs 001 to 007 work as before.
- `/mcp`, `GET /version` and health are unaffected.

## Acceptance test (I write this)
File: `testBuilding/src/test/java/acceptance/RequestSizeAcceptanceTest.java`

It sends HTTP requests to `/graphql` at and over the limit.

## Unit tests the agent must add
- The boundary, with and without a `Content-Length` header.
- Other ways of writing the `/graphql` path that reach GraphQL are limited too.

## Out of scope
- Capping the response size directly
- Limiting the size of `/mcp` requests (untested)
- Rate limiting and authentication
- Making the limit configurable

## Open questions
None.
