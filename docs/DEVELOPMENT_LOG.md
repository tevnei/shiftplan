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

## 2026-12-14 — tevnei — Phase 3A core scheduling engine

- Replaced the domain placeholder with a pure `SchedulingEngine` for assignment validation, recommendations, cancellation existence checks, and replacement validation. It depends on `shared` and JDK time APIs only.
- Encapsulated employees, availability, shifts, assignments, and business time zone in `SchedulingContext`; split assignment validation into policy, employee, conflict, weekly-limit, and capacity checks while retaining the established validation order.
- Split `SchedulingEngine` orchestration from private assignment-validation and business-week calculation components to keep each class focused without changing public calls or scheduling behavior.
- Corrected availability interval selection after the developer's test report showed adjacent availability windows were not both considered: the validator now considers every valid interval that intersects the shift before checking gap-free coverage.
- Added domain unit tests for complete/fragmented availability, exact-touch and overlapping shifts, duplicate assignment, per-employee weekly limits and the 2,400-minute ceiling, business-week boundaries, spring and autumn DST week lengths, shift capacity, stable recommendation ordering, cancellation, and replacement success/failure without input mutation.
- Updated `docs/DOMAIN_SCHEDULING.md` with the context-based service API, violation mapping, time calculation, and the requirement that server transactions revalidate before writes.
- Verification: the developer reports that the local build and domain unit tests passed after the adjacent-window fix. Domain JaCoCo results: instruction coverage 95%, branch coverage 78%, line coverage 151/154, method coverage 54/55, and class coverage 8/8. The build and coverage run were performed in ordinary PowerShell; this environment did not rerun them.
