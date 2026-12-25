# 006 – Reject unknown MCP tool arguments

## Goal
An agent that misspells an argument is told so, instead of getting a result it
thinks is filtered.

## Rules
- A call to `list_elements` or `get_element` with an argument the tool does not
  declare is a tool error (`isError` true).
- The error message contains the name of each unknown argument.
- Argument names are case-sensitive: `Category` is unknown.
- An unknown argument is an error even when the other arguments are valid.
- No element data is returned with the error.
- The server keeps serving later calls.
- Each tool's input schema says no other arguments are allowed
  (`additionalProperties` false).
- Calls with only declared arguments behave as in spec 004, including null and
  omitted arguments.
- A call with no arguments to `list_elements` still returns every element.

## Acceptance test (I write this)
File: `testBuilding/src/test/java/acceptance/McpArgumentsAcceptanceTest.java`

It starts the app on a random port and calls the tools with an MCP client. It
checks every rule above.

## Unit tests the agent must add
- Any new class or method, including a call with several unknown arguments.

## Out of scope
- GraphQL (it already rejects unknown arguments)
- The `Origin` check (spec 005)
- Suggesting the intended argument name
- Unknown arguments whose value is null. The MCP SDK drops null values before
  the app sees them, so they are treated as omitted (untested).

## Open questions
None.
