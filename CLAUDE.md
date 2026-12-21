# building-data-service

Spring Boot 4 app (Java 21, Gradle) in `testBuilding/`. Exposes GraphQL, REST
(`GET /version`), an MCP server, and Actuator health.

## Commands (run from repo root)
- Full check: `./testBuilding/gradlew -p testBuilding build`
- One test: `./testBuilding/gradlew -p testBuilding test --tests 'com.building.data.services.testBuilding.VersionControllerTests'`
- Smoke: `./testBuilding/gradlew -p testBuilding bootJar && bash .github/smoke.sh`

## Rules
1. Follow `docs/workflow.md`.
2. Work from exactly one spec in `specs/`. If it is unclear, stop and ask.
3. One spec, one branch, one pull request.
4. Never edit human-owned files: `.claude/`, `.github/`, `CLAUDE.md`,
   `docs/workflow.md`, `testBuilding/src/test/java/acceptance/`.
5. Never weaken, skip, or delete a test.
6. Keep the `Co-Authored-By` line on every commit.
7. "Done" means the full check passed.
