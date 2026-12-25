# 008 – Limit the size of GraphQL requests

## Goal
A small request cannot get back a huge response by padding a query with very
long alias names.

## The problem
The limits from spec 007 count fields, not the length of their names. An alias
is repeated in the response once for every element, so a request of about 1 MB
can get back about 200 MB.

## Who may call `/graphql`
The same callers as before. This spec only rejects requests that are too big,
and queries with aliases that are too long.

## The limits
- A request body of up to 10,240 bytes is accepted.
- A body of 10,241 bytes or more is rejected with status `413`.
- An alias of up to 128 characters is accepted.
- A query with an alias of 129 characters or more returns an error containing
  `alias longer than 128 characters`, and no data.

The size limit alone is not enough: a long alias written once in a fragment is
repeated every time the fragment is used.

## Rules
- The whole body counts, however it is filled: query, variables, operation name,
  extensions or whitespace.
- The limit counts bytes, not characters.
- It applies when the request has no `Content-Length` header (chunked).
- A rejected request or query fetches no data.
- The alias limit applies wherever the alias is written: at any depth, and in
  named or inline fragments.
- The server keeps serving later requests.
- The limits from spec 007 still apply to requests within the size limit.
- A query within all the limits that uses long aliases gets a response under
  5 MB, including when the aliases are in fragments.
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
