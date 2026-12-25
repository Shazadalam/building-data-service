# 009 – Answer null values with a clear error

## Goal
A request that sends `null` where a value is required gets a message saying
so, never a `500` or an `INTERNAL_ERROR`.

## The problem
A variable with a default, such as `$v: Boolean = true`, may be used where a
value is required. If the request then sends `"v": null`:
- in `@include` or `@skip`, the server answers `500`;
- in a required argument, such as `element(id:)`, it answers
  `INTERNAL_ERROR`.

A request body of just `null` also answers `500`.

## Who may call `/graphql`
The same callers as before.

## Rules
- A `null` variable declared without `!`, used where a value is required in a
  directive or an argument, returns an error containing `Variable 'v' must not be null`, where
  `v` is the variable's name. There is no data and nothing is fetched.
- This applies wherever the use is written: any depth, inline fragments and
  named fragments.
- Only the operation that runs is checked.
- A variable declared with `!` keeps the error it gives today.
- Leaving the variable out still uses its default.
- A `null` variable used only where `null` is allowed, such as
  `elements(level:)`, works as before.
- A request body of `null` answers `400`.
- The server keeps serving later requests.
- The limits from specs 007 and 008 still apply.
- The queries in specs 001 to 008 work as before.

## Acceptance test (I write this)
File: `testBuilding/src/test/java/acceptance/NullValueAcceptanceTest.java`

It sends HTTP requests to `/graphql`.

## Unit tests the agent must add
- Each rule above for any new class, including a variable used both where
  `null` is allowed and where it is not.

## Out of scope
- Other bad requests that already answer `400` or a GraphQL error
- MCP tool arguments
- `includeDeprecated` in schema introspection. graphql-java declares it as
  optional but answers `INTERNAL_ERROR` to a `null` (untested).
- Lists and input objects: the schema has none as arguments (untested)
- Documents that contain a `subscription`. The schema has none, and some of
  them answer `500`, with or without a `null`. Left for a later spec.

## Open questions
None.
