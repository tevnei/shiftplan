# ShiftPlan development log

## 2026-12-13 — tevnei — Phase 1 engineering foundation

- Added the Gradle multi-project foundation with `shared`, `domain`, `server`, and `client` modules, pinned JDK 21 toolchain configuration, and initial API model.
- Added Ktor server and HTTP CLI entry points, JaCoCo/Detekt/JUnit configuration, CI workflow, Docker files, README, and contributor guidelines.
- Verification attempted: `gradlew.bat clean check --no-daemon` with JDK 21. It could not complete in the Codex environment: the sandbox denied loopback socket access required by the Gradle daemon (`Permission denied: getsockopt`), and Maven Central access was blocked by the local sandbox proxy. No build or test pass is claimed.
- Git inspection: the supplied working directory is not initialized as a Git repository; no repository was initialized and no commit was made.

## 2026-12-14 — tevnei — Phase 2 shared models and API contract

- Replaced the initial staff placeholder with serializable Employee, Availability, Shift, Assignment, request/response, report, recommendation, and unified API error contracts.
- Added an ISO-8601 UTC `UtcInstant` serializer and shared-module round-trip tests for entities, write requests, recommendation responses, report responses, and errors.
- Added architecture, REST API, and normative business-rule documents. Defined role matching, full availability coverage, interval and week semantics, the 40-hour cap, conflict checks, repeated assignment behavior, and deterministic recommendation ties.
- Design decisions and their reasons are recorded in `BUSINESS_RULES.md`; recurring availability, persistence, route handlers, the scheduling engine, and CLI workflows remain out of scope.
- Verification: the developer reports that `gradlew.bat clean build` completed successfully in ordinary PowerShell with JDK 21. This environment did not rerun Gradle; the earlier sandbox attempt remained blocked before Gradle started by Wrapper lock-file access.
