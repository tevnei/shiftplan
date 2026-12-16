# ShiftPlan development log

## 2026-12-16 - Phase 6.1, v1.0.1 candidate - OpenAI Codex on fix/final-compliance

- Applied the supplied audit to shared UTC bounds, server transactional edit and assignment checks, historical hours, JSON parsing and SLF4J logging. Updated contracts, module guides, README references and AI disclosure. The chosen backfill policy locks an ended shift on first confirmation. This limits multi-person backfill. No historical data was rewritten.
- Added server HTTP regressions and client default-argument, coroutine suspension and path validation tests. Corrected a missing Shift import after the first compile failed. `gradlew.bat :server:check --console=plain --continue` then passed.
- Windows, OpenJDK 21.0.2. Three consecutive runs of `gradlew.bat clean check build --rerun-tasks --no-build-cache --console=plain --continue` passed in 39, 36 and 39 seconds with 38 tasks executed each. Final JUnit XML counted 91 tests (13 shared, 14 domain, 31 server, 33 client), zero failures, errors or skips. Detekt and all JaCoCo gates passed unchanged. Instruction counts were identical across runs (shared 2348/2591, domain 1106/1120, server 5964/6363, client 4662/4726). Client reached 98.646% against 98.201%, with final branch coverage 107/124. The historical CI failure's exact cause remains unproven.
- `node scripts/acceptance.mjs` in TAR, `--zip` and `--compose --export-image` modes passed 22/22 each, including concurrent 201/409, outage handling and restart persistence. Compose recreated a healthy non-root, read-only container on the same volume. The exported Linux amd64 image reloaded via `docker load` with the same ID `sha256:e2b2998e61e1f34b0959240278bca3aa1ebf950ca7ef12e5731893eb111b49bf`.
- `node --test scripts/release.test.mjs` and `node scripts/release.mjs` with `check`, `stage --image` and `verify --image` passed. Preserved previous staging in build/release-1.0.0. The seven candidate assets include the Docker archive covered by SHA-256. Git index records gradlew mode 100755.
- Local preparation only. Hosted Linux/Windows CI and publication have not run for this candidate. Review contract changes with owners. The audit's branch protection limitation, missing PR #18 approval, Board status, assessor access, final report and individual declarations remain separate handoffs. No historical review, meeting or human sign-off is inferred.


## 2026-12-16 — tevnei — Phase 6 release engineering (#7)

- Recovered the in-progress Gradle, VERSION, Dockerfile and Compose work on feature/release-engineering. Confirmed a successful earlier 38-task build and reused the pinned JRE image. Tightened the Docker context and version handling. Added ZIP and Compose acceptance modes, release staging and rejection tests, changelog, deployment instructions and a gated tag workflow that publishes the verified artifacts without rebuilding them.
- Windows JDK 21 `gradlew.bat clean check build :client:installDist :server:installDist --console=plain --continue` passed in 52s with 34 tasks executed and six cached. All four archive hashes matched the recovered build. Reports showed 86 passing JUnit tests, zero Detekt findings and four passing coverage gates.
- `node scripts/acceptance.mjs --zip` passed 22/22. Fixed a Docker inspect field name and closed probe connections across container recreation after ECONNRESET. `node scripts/acceptance.mjs --compose` then passed 22/22 with different healthy non-root containers using the same SQLite volume. Temporary projects were removed. Linux client TAR help passed in an isolated Temurin container.
- `node --test scripts/release.test.mjs`, `node scripts/release.mjs check`, `stage`, `verify` and `sha256sum --check SHA256SUMS.txt` passed. [Phase 6 evidence](PHASE6.md) records checksums, transcripts and limits. Issue lookup returned 404. Hosted CI, branch rules and publication remain unverified. No tag or release was created.

## 2026-12-15 — tevnei — Phase 5 quality gates and performance profiling (#4, #6)

- Measured baseline a7423fd, added 20 Shared, Domain and Server tests and wired module JaCoCo checks into Gradle and the Windows/Linux CI matrix. Added the aggregate ShiftPlan quality gates check. Client counters stayed unchanged. [Coverage, JFR evidence and reproduction](phase5/README.md).
- Ran `gradlew.bat clean check build --rerun-tasks --no-build-cache --console=plain --continue` on JDK 21. Baseline passed. Intermediate runs failed a Detekt line-length check and Shared/Server coverage gates, then Server branch coverage alone at 79.25%. Corrected the line and added contract, asynchronous delivery, SQL failure and week-boundary tests. Final run passed all 38 tasks, 86 JUnit tests, four Detekt checks and all JaCoCo gates. Final instruction/branch percentages were Shared 90.895/85.393, Domain 98.750/96.154, Server 93.552/83.750 and Client 98.201/82.258.
- Ran `gradlew.bat :server:profileScheduling -PprofileName=before` and the same task with `-PprofileName=after`, then `node scripts/profile-summary.mjs` with each recording name. Indexed per-employee recommendation inputs and reused business week bounds. Across seven rounds of the 400-worker case, service median fell from 45.03 to 10.52 ms per call. Separate SQLite snapshot median increased from 8.18 to 10.35 ms. No SQL changes.
- `node scripts/acceptance.mjs` passed 22/22 packaged operations on Windows. Hosted Linux CI and remote required-check settings remain unverified. GitHub returned 404 for both issue lookups.

## 2026-12-15 — tevnei — Phase 4 system integration (#5)

- Checked all four module dependencies and the 22 CLI/API operations. Fixed empty routing and media error responses, internal type names in malformed JSON errors and invalid server port fallback. Added server regression tests, LF wrapper policy, packaged acceptance script and Windows/Linux CI invocation. Updated running and contract documentation without changing DTOs or business rules.
- Baseline `gradlew.bat clean check build --console=plain --continue` passed with 15 cached tasks. First uncached verification found one Detekt line-length issue. After correction `gradlew.bat clean check build --rerun-tasks --no-build-cache --console=plain --continue` passed all 34 tasks, 66 JUnit tests, four clean Detekt reports and JaCoCo report generation.
- The first packaged run was blocked at taskkill in the sandbox. After cleanup, `node scripts/acceptance.mjs` passed on Windows outside the sandbox, including restart, offline handling, concurrent confirmations and 22/22 operations. Git Bash launcher smoke checks passed. [Evidence and limitations](PHASE4.md) include the transcripts. Native Linux awaits CI. GitHub returned 404 for Issue #5.

## 2026-12-15 — zhouhangyu1234 — Phase 3C acceptance and user guide

- Checked the five CLI groups against all 22 v1 operations and the server routes. Added client/README.md with launcher instructions, a scheduling walkthrough, all commands and exit codes. Updated the root README to reflect the implemented API.
- Added client acceptance tests for headers, optional fields, success messages, tables, unexpected HTTP status and media type, and structured conflict errors. Rejected server port zero and checked UTF-8 JSON responses. Fixed two issues observed with the Windows launcher. The matching SLF4J 2.0.17 no-op runtime provider prevents startup warnings on stderr. ASCII table borders avoid garbled line drawing.
- JDK 21 verification passed with `gradlew.bat clean check build --console=plain --continue` after adding the logging provider. Final `gradlew.bat clean check build --rerun-tasks --no-build-cache --console=plain --continue` passed with all 34 tasks executed. All four module Detekt reports were clean. JUnit ran 31 client, 16 server, 10 domain and 6 shared tests with zero failures, errors or skips.
- Client JaCoCo covered 4641/4726 instructions (98.20%), 102/124 branches (82.26%), 452/456 lines (99.12%), 208/212 methods and 51/51 classes. No quality settings changed.
- Ran the packaged Windows client against the packaged server on a temporary port with an isolated SQLite database and UTC. Health and all 22 operations passed on both runs. Verified replacement retained the assignment ID, 240 minutes, one open place, rejected duplicate confirmation and referenced deletion, second cancellation and malformed UUID. The final run also checked the table borders and employee ID. Stopped the test server after each run.
- Windows only. GitHub returned 404 for issues 13–16, so acceptance used the supplied Phase 3C scope, local contract and implementation. Exclude the pre-existing untracked build-errors.txt and all generated files from any commit.

## 2026-12-15 — zhouhangyu1234 — Phase 3C.3 CLI output and errors

- Updated client commands to render terminal tables with Clikt's existing Mordant library. Added weekly totals, staffing counts, UTC interval labels, empty results, concise write confirmations and global `--json` for successful responses. Added Monday, headcount and recommendation limit checks.
- Standardized stderr diagnostics and exit codes. Success returns 0, invalid input 1, missing resources 3, conflicts 4, connectivity failures 5 and server or response errors 6. Structured errors include supplied details and request IDs.
- Added eight TerminalOutputTest cases and expanded ShiftPlanCliTest. Fixed duplicate imports and Detekt TooManyFunctions after the first build. The next run exposed Clikt's input exit code of 1. Aligned HTTP 400 with that code and verified both paths.
- JDK 21 `gradlew.bat clean check build --console=plain --continue` passed with 19 tasks executed and 15 from cache. Client Detekt, JaCoCo and 26 tests ran with no failures or skips. Other modules' tests came from cache. CLI tests used a loopback HTTP fixture, without a live ShiftPlan server.

## 2026-12-15 — zhouhangyu1234 — Phase 3C.2 CLI commands

- Added 22 Clikt operations under employee, availability, shift, schedule and report in client. Each command calls the existing HTTP client. Added group and command help, JSON output, delete and cancellation confirmations, input checks and field-level error messages. Kept the no-argument health check.
- Extracted HttpTestFixture and added ten CLI tests for command routing, options, payloads, output, help, invalid arguments and URLs, conflict handling and health. Tests use a loopback HTTP fixture. Live server integration remains unverified.
- Ran `gradlew.bat clean check build --console=plain --continue` with JDK 21. Fixed Detekt MaxLineLength and ComplexCondition findings across two failed runs. Final build passed with 19 tasks executed and 15 from cache. Client Detekt and JaCoCo ran. All 18 client tests passed without skips. The remaining modules' tests came from cache.

## 2026-12-15 — zhouhangyu1234 — Phase 3C.1 HTTP client

- The developer also confirmed the successful 3C.1 build before starting 3C.2.
- Added ShiftPlanClient and BusinessApi in client for all 22 v1 operations using Ktor CIO and shared DTOs. Routed the existing CLI health check through the same transport. Preserved HTTP status, structured errors and request IDs, and distinguished malformed responses from connectivity failures.
- Added eight ShiftPlanClientTest cases using a loopback HTTP server. These cover all business routes, JSON payloads, filters, empty deletes, error responses and connection refusal. No live ShiftPlan server integration was run.
- JDK 21 verification with `gradlew.bat clean check build --console=plain --continue` initially passed before tests were added. The next run passed tests but failed Detekt on SwallowedException. Preserved the cause in CliktError and reran successfully. Client Detekt, eight tests and JaCoCo ran, with other modules' tests restored from cache. No open blockers.

## 2026-12-15 — Yumiko1113 — Phase 3B.4 Server acceptance

- Reviewed all 22 v1 operations against shared DTOs and the API, business and domain documents. Recorded the checklist and single-instance SQLite limits in `server/README.md`. No shared contract or quality configuration changes in this step.
- Fixed missing cancellation status, inconsistent UUID and timestamp handling, local week enforcement, deactivation and affected assignment checks. Serialized partial updates and report snapshots, checked delete counts and protected against implicit commit after rollback failure.
- Extended repository rollback checks and added seven HTTP acceptance tests covering restart, concurrent writes, failed replacement including an SQLite trigger failure, protected edits, local week boundaries, reports and error responses.
- The sandbox blocked Wrapper network access. Ran with local JDK 21 outside the sandbox. An intermediate `gradlew.bat :server:check --console=plain --continue` flagged one long line. Corrected it and reran successfully. Final `gradlew.bat clean check build --console=plain --continue` passed with 19 tasks executed and 12 from cache. Server Detekt, tests and JaCoCo ran. JUnit reported 16 Server, 10 domain and 6 shared tests with zero failures, errors or skips. Domain and shared tests came from cache. Client had no test sources.
- Server JaCoCo covered 4889/6054 instructions (80.76%), 212/386 branches (54.92%), 666/706 lines (94.33%), 195/209 methods and 48/51 classes. Multi-process writes and load testing remain unverified. Exclude local build logs and runtime files from any later commit.

## 2026-12-15 — yumiko1113 — Phase 3B.3 build verification

- Fixed the Server scheduling violation import and moved conflict validation out of `SchedulingService` to meet the existing Detekt function limit. Named the week length constant and corrected the Ktor `contentType` test import.
- Reviewed Server scheduling code, tests, and dependency declarations. Kept the existing dependency versions and quality gate settings.
- `gradlew.bat clean check --no-daemon --console=plain --continue` passed with JDK 21 (`BUILD SUCCESSFUL`); Server compilation, tests, Detekt and JaCoCo report completed. The default JDK 25 attempt failed before verification.

## 2026-12-14 — yumiko1113 — Phase 3B.3 build issue fix

- Read the root `build-errors.txt`; it reports one failure: Detekt `TooManyFunctions` on `SchedulingService` (21 functions, limit 11).
- Moved weekly assignment/report queries into `ScheduleReportService` and edit-protection checks into `SchedulingEditGuard`, updating API wiring. The guard now performs protected employee, shift, and availability writes/deletes in the same SQLite transaction as validation.
- Reviewed affected API/service references and scanned Server main Kotlin files for lines over 120 characters; `git diff --check` reported no whitespace errors.
- Verification attempted: `gradlew.bat build --no-daemon --console=plain` could not start because Windows denied access to the Gradle 8.14 wrapper distribution lock file under `C:\Users\20143\.gradle`. Compilation, tests, and Detekt remain unverified here; developer verification is required.

## 2026-12-14 — yumiko1113 — Phase 3B.2 verification

- The developer reports that the Phase 3B.2 local build completed successfully in ordinary PowerShell. This environment did not rerun the build.

## 2026-12-14 — yumiko1113 — Phase 3B.3 scheduling workflows

- The developer reports that the Phase 3B.2 local build passed in ordinary PowerShell.
- Added server orchestration using the existing `SchedulingEngine` for recommendations, atomic assignment confirmation/replacement/cancellation, week-scoped assignment listing, and weekly schedule, hours, and unfilled-shift reports. Added transaction-aware repository operations so confirmation and replacement validate and persist through the same SQLite connection transaction.
- Routed employee, availability, and shift edits through scheduling checks for future confirmed assignments; availability deletion and shift headcount reductions are protected.
- Added scheduling API integration tests for recommendation/confirmation/report behavior, invalid recommendation limits, replacement, and cancellation. Updated server usage documentation.
- Verification: `gradlew.bat :server:compileKotlin --no-daemon --console=plain` was attempted but the Wrapper could not open the Gradle 8.14 distribution lock file under the user Gradle directory (`FileNotFoundException`/access denied). New code and tests have not been compiled or executed in this environment; ordinary PowerShell verification is required.

## 2026-12-14 — yumiko1113 — Phase 3B.1 verification report

- The developer reports that the local Phase 3B.1 build completed successfully in ordinary PowerShell. This result was reported by the developer; no build was run in this environment.

## 2026-12-14 — yumiko1113 — Phase 3B.2 REST CRUD foundation

- Added employee, employee availability, and shift CRUD routes under `/api/v1`, including active/role filters and half-open overlap list queries. Created resources receive server-generated UUIDs.
- Added validation for display names, role slugs, weekly minute limits, interval order and precision, required query parameters, path UUIDs, and empty PATCH requests. Added uniform shared error payloads for invalid requests, missing resources, referenced resources, and unexpected failures.
- Added API tests for employee create/list/update/delete, filtering, invalid values, malformed JSON, malformed IDs, and missing resources. Added `server/README.md` describing run configuration and implemented endpoints.
- The developer reported Phase 3B.1 local build success. Phase 3B.2 build/tests were not run in this environment; verification is pending in ordinary PowerShell. Global Detekt settings were not changed.
- Assignment workflows, recommendations, reports, and scheduling-rule checks for edits are outside this sub-stage.

## 2026-12-14 — yumiko1113 — Phase 3B.2 Detekt cleanup

- Read the latest 13-finding Server Detekt report. Split employee and shift route handlers into smaller operation functions, extracted PATCH emptiness and shared validation helpers, and replaced swallowed parse exceptions with `runCatching` result handling.
- Moved `ApiFailure` into a matching `ApiFailure.kt` file and extracted route-level persistence failure mapping. Replaced reported weekly-minute and seconds constants with named constants.
- Static review only; no build or Detekt run was performed. Developer verification remains pending.

## 2026-12-14 — yumiko1113 — Phase 3B.2 route decomposition

- Split the route definitions into employee, availability, and shift files while retaining the `/api/v1` registration entry point and existing paths/status behavior.
- Moved UUID and UTC whole-minute parsing into `RequestParsing.kt`, with field-specific `INVALID_REQUEST` errors; role, interval, and employee policy checks remain centralized in `RequestValidation.kt`.
- Static scan found no wildcard imports or lines over the configured 120-character threshold in the API source files. No build or Detekt run was performed; verification remains pending.

## 2026-12-14 — yumiko1113 — Phase 3B.2 REST CRUD foundation

- Added employee, availability, and shift CRUD routes under `/api/v1`, including filters and time-overlap list queries, with UUID generation for created resources.
- Added request validation for names, role slugs, weekly minute limits, intervals, query parameters, path UUIDs, and empty PATCH requests. Added shared-shape error responses for invalid requests, missing resources, referenced resources, and unexpected failures.
- Added API tests for employee lifecycle, query filtering, validation errors, malformed JSON, invalid IDs, and not-found responses. Added `server/README.md` with run configuration and current endpoint scope.
- Verification: not run in this environment; developer verification is pending. No quality gate configuration was changed.
- Scope note: scheduling-rule checks for edits that could invalidate confirmed assignments remain for the business workflow stage; assignment CRUD, recommendations, and reports are also out of this sub-stage.

## 2026-12-14 — yumiko1113 — Transaction failure safety

- Added a function-local Detekt suppression at the SQLite transaction boundary, with an English comment explaining that all `Throwable` failures must trigger rollback.
- Transactions now roll back after any uncommitted failure; rollback and auto-commit restoration SQL failures are suppressed onto the original failure when one exists.
- Added a test covering a non-`Exception` `Error`, rollback failure, and preservation of the original failure. No build or Detekt run was performed; developer verification is pending.

## 2026-12-14 — yumiko1113 — SQLite transaction exception handling

- Refactored SQLite transaction rollback handling to catch `Exception` and `Error` separately, avoiding a broad caught type while covering failures from the transaction block or commit.
- Rollback failures are attached as suppressed exceptions so the original failure remains the one rethrown. No build or Detekt run was performed; developer verification is pending.

## 2026-12-14 — yumiko1113 — Phase 3B.1 database quality fixes

- Read the reported Server Detekt text report and reformatted the database repositories and persistence tests, replacing wildcard imports and shortening the reported long lines.
- Narrowed transaction rollback handling to `Exception`; rollback is still attempted before the original failure is rethrown.
- Reviewed current persistence source for the reported wildcard-import and overlong-line findings. No build or Detekt rerun was performed; developer verification is pending.

## 2026-12-14 — yumiko1113 — Phase 3B.1 SQLite persistence

- Added SQLite schema initialization for employees, availability, shifts, and assignments, including foreign keys, uniqueness and data constraints, and query indexes.
- Added repositories for all four shared entity types and a synchronized transaction boundary that commits on success and rolls back on failure.
- Added server persistence tests for save/reload, foreign-key protection, and transaction rollback.
- Verification: not run in this environment; the developer will run `gradlew.bat clean check` in ordinary PowerShell.
- Handoff: REST routes and business orchestration remain for later Phase 3B sub-stages.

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
