# ShiftPlan contributor instructions

## Project boundaries

- Preserve the four-module dependency graph: `domain -> shared`, `server -> domain + shared`, `client -> shared`.
- Keep `domain` independent of Ktor, SQLite, CLI libraries, and transport concerns.
- Keep server persistence and business coordination on the server; the CLI communicates over HTTP.
- Do not introduce out-of-scope web/mobile clients, payroll, AI models, or complex permissions.
- Do not implement a later phase's product behavior until that work is requested.

## Engineering rules

- Use Kotlin/JVM and JDK 21. Keep dependency and plugin versions explicit and reviewed; do not upgrade versions as drive-by cleanup.
- Use the Gradle Wrapper, Kotlin DSL, JUnit 5, JaCoCo, and Detekt. Do not weaken quality gates to make a build pass.
- Add tests with behavior changes. Run `./gradlew clean check` (or `gradlew.bat clean check` on Windows) before reporting a change as verified.
- Never claim a build, test, or static check passed unless its command completed successfully.
- Keep secrets, local databases, build outputs, and machine-specific configuration out of version control.
- Do not commit, push, or merge unless explicitly requested.

## Team collaboration

- Respect the responsibility split in `README.md`; coordinate shared contracts and API behavior with the relevant owner.
- Treat changes to `shared` DTOs or `docs/API_CONTRACT.md` / `docs/BUSINESS_RULES.md` as cross-team contract changes; check server and client impact before marking a contract stable.
- Record completed work and actual verification results in `docs/DEVELOPMENT_LOG.md` following `docs/DEVELOPMENT_GUIDELINES.md`.
- Keep project documents focused on ShiftPlan; do not describe unrelated reference projects.
