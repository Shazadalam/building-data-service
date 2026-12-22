# 001 – Load building elements

## Goal
When the app starts, load a made-up building model as individual elements
(walls, doors, windows, rooms) from one JSON file. A client can list them or
fetch one by ID over GraphQL. Later specs build on this.

## Data
- File: `testBuilding/src/main/resources/data/elements.json`, read once at
  startup and kept in memory. No database.
- Exactly 200 elements across "Level 1", "Level 2" and "Level 3".
- Each element has `id` (unique), `category` (WALL, DOOR, WINDOW or ROOM),
  `name`, `level`, and `properties`: name/value pairs, both strings, may be empty.
- These three must appear exactly as written. Generate the other 197.

| id          | category | name                  | level   | properties                         |
|-------------|----------|-----------------------|---------|------------------------------------|
| wall-L1-001 | WALL     | Exterior Wall 200mm   | Level 1 | fireRating=120 min, length_mm=6000 |
| door-L2-003 | DOOR     | Single Flush Door 900 | Level 2 | width_mm=900                       |
| room-L3-010 | ROOM     | Meeting Room 3.10     | Level 3 | area_m2=24.5                       |

- Bad data stops startup with a message naming the element: a duplicate id,
  a missing field, or an unknown category or level.

## API
```graphql
type Query {
  elements: [Element!]!
  element(id: ID!): Element        # null when not found
}
type Element {
  id: ID!
  category: Category!
  name: String!
  level: String!
  properties: [Property!]!         # sorted by name
}
enum Category { WALL DOOR WINDOW ROOM }
type Property { name: String! value: String! }
```

## Acceptance test (I write this)
File: `testBuilding/src/test/java/acceptance/LoadAcceptanceTest.java`
1. Given the app has started, when I query `elements`, I get exactly 200.
2. When I query `element(id: "door-L2-003")`, every field matches the table
   and `properties` holds only width_mm = "900".
3. When I query `element(id: "wall-L1-001")`, `properties` is
   fireRating = "120 min", then length_mm = "6000", in that order.
4. When I query `element(id: "no-such-id")`, the result is null, not an error.

## Unit tests the agent must add
- Each bad-data rule stops startup, with the element id in the message.

## Out of scope
- Filtering by category or level (002), links between elements (003), MCP tools (004)
- Writes, a database, reloading the file, authentication
- `data/buildings.csv`: delete it

## Open questions
None.

## My estimate without an agent
2 minutes