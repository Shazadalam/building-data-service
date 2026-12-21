# How we work in this repo

You (the agent) write the code. Only I define the work, merge it, and change
the harness (CLAUDE.md, .claude/, .github/, acceptance tests).

## Before the code
Step 1. Spec (ME)
- I write the goal and the acceptance test.
- Do not start without both. If anything is unclear, stop and ask me.

## Inner loop: minutes, on my laptop
Step 2. Build (YOU)
- Show me a short plan and wait for my approval.
- Write the code on a new branch, inside the sandbox.
- Run the tests. If they fail, fix the code and run them again.
- Never edit the acceptance test to make it pass.

Step 3. Review (REVIEWER AGENT)
- Start the reviewer agent with fresh context.
- It compares the change with the spec and reports problems. It edits nothing.
- Fix the findings that are valid (back to step 2). List any you rejected, and why.
- When the review is clean, ask me before you push, then open a pull request.

## Outer loop: hours, on GitHub
Step 4. CI gates (SCRIPT)
- CI runs tests, coverage, security scans and the human-owned-files check.
- If a check fails, go back to step 2. Never skip or weaken a check.

Step 5. Review and merge (ME)
- I read every change, then merge it or send it back to step 2.
- Never merge, approve or label a pull request yourself.

Step 6. Smoke test (SCRIPT)
- The merged build starts and gets a basic check.
- If it works, it is tagged as a release. If not, tell me and stop.

## After each spec
Step 7. Record the miss, change the harness (ME)
- For each mistake the checks missed, suggest one lesson and one small harness change.
- Only suggest it. I make the change and merge it before the next spec.
- Then we return to step 1.

## Always stop and wait for me
- After your plan in step 2
- Before you push or open a pull request
- After the pull request is open
- Any time a step needs a file that only I can change