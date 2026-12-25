# 007 – Limit wide GraphQL queries, and close the depth bypass

## Goal
One request cannot ask for the data many times over by repeating fields under
different aliases, or get past the depth limit by using fragments.

## The bug this fixes
The depth limit from spec 003 counts a fragment only where it is first used.
A query that uses a fragment near the top, then again deeper down, is accepted
beyond depth 6.

## The limit
- A query's complexity is the number of fields it selects, counted at every
  level. Each alias and each use of a fragment counts again. List sizes do not
  change the count.
- `{ elements { id } }` is 2.
- A complexity of 100 is allowed. 101 or more is rejected.

## Rules
- A query that is too wide returns an error containing
  `fields which exceeds maximum allowed 100`, and no data. No field is fetched.
- The same field written twice without an alias counts twice.
- The limit applies to `/graphql`, however the fields are spread: root aliases,
  nested aliases or fragments.
- `__typename` counts like any other field.
- The depth limit stays at 6 and counts every use of a fragment. Its error now
  contains `exceeds maximum allowed depth 6`.
- A query asking for every field of an element, its host and its hosted
  elements is allowed.
- The queries in specs 001 to 003 work as before.
- MCP, `GET /version` and health are unaffected.

## Acceptance test (I write this)
File: `testBuilding/src/test/java/acceptance/QueryWidthAcceptanceTest.java`

It sends queries at and over the limit.

## Unit tests the agent must add
- The boundary: 100 is allowed, 101 is rejected.
- `QueryLimitsTests` may be changed to expect the new depth message. No
  assertion may be removed or loosened.

## Out of scope
- Weighting fields by list size
- Rate limiting and request size limits
- Changing what schema introspection allows (untested)
- Making the limits configurable

## Open questions
None.
