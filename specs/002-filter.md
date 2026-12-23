# 002 – Filter building elements

## Goal
A client can narrow the `elements` query by category, by level, or both.

## API
```graphql
type Query {
  elements(category: Category, level: String): [Element!]!
}
```

## Rules
- With no arguments, all elements are returned, as in spec 001.
- `category` returns only elements of that category.
- `level` returns only elements whose level matches exactly (case-sensitive).
- With both, an element must match both.
- An argument passed as null is the same as leaving it out.
- An unknown level returns an empty list, not an error.
- A category outside the enum is a GraphQL error.
- Results keep the same order as the unfiltered list.

## Acceptance test (I write this)
File: `testBuilding/src/test/java/acceptance/FilterAcceptanceTest.java`

## Out of scope
- Links between elements (003), MCP tools (004)
- Filtering by name or properties, sorting, pagination

## Open questions
None.