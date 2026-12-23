# 003 – Link doors and windows to walls

## Goal
A client can ask which wall a door or window sits in, and which doors and
windows a wall holds.

## Data
- In `elements.json`, every DOOR and WINDOW gets a `hostId`: the id of a WALL
  on the same level. WALL and ROOM elements have no `hostId`.
- These two must be exactly as written. Choose the rest.
    - `door-L2-003` is hosted by `wall-L2-001`.
    - `window-L1-001` is hosted by `wall-L1-001`.
- Bad data stops startup with a message naming the element: a door or window
  with no `hostId`, a `hostId` that does not exist, is not a wall, or is on
  another level, or a wall or room that has a `hostId`.

## API
```graphql
type Element {
  # existing fields, then:
  host: Element            # null for walls and rooms
  hosted: [Element!]!      # empty unless a wall with doors or windows
}
```
`hosted` keeps the same order as the `elements` query.

## Acceptance test (I write this)
File: `testBuilding/src/test/java/acceptance/LinksAcceptanceTest.java`

## Unit tests the agent must add
- Each bad-data rule stops startup, with the element id in the message.
- Existing unit tests that build a door without a host may be given one, but
  no assertion may be removed or loosened.

## Out of scope
- Rooms and their bounding walls, MCP tools (004)
- Filtering by host, writes, a database

## Open questions
None.