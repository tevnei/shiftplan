# Phase 4 system acceptance · Issue #5

2026-12-15 · tevnei · `feature/system-integration` · base `85c384d` plus working tree changes. The GitHub issue lookup returned 404. Scope follows the supplied checklist, v1 contract and business rules.

## Reproduce

Run from the repository root with JAVA_HOME pointing at JDK 21, Node.js 22 or 24 and tar on PATH. On Windows use `.\gradlew.bat` in place of `sh gradlew`.

```sh
sh gradlew clean check build --rerun-tasks --no-build-cache --console=plain --continue
node scripts/acceptance.mjs
```

The script extracts both TARs and starts the packaged server on a temporary port. Run it on a trusted host because the server binds all interfaces without authentication. It uses generated test data, a private temporary SQLite file and Asia/Shanghai. Windows uses taskkill on the child process tree for the restart. The script removes its temporary directory on completion.

## Results

Windows, OpenJDK 21.0.2, Node 24.13.0. All 34 Gradle tasks executed without cache. JUnit XML reported zero failures, errors and skips. All four Detekt XML reports contained zero findings and all four JaCoCo XML reports were generated.

| Module | Project dependencies | JUnit tests | Verified boundary |
| --- | --- | ---: | --- |
| shared | none | 6 | IDs, UTC, JSON models and errors |
| domain | shared | 10 | Eligibility, availability union, half-open overlaps, weekly limits, capacity, ranking |
| server | domain, shared | 19 | HTTP status and validation, configured week, SQLite transactions and reports |
| client | shared | 31 | CLI arguments, HTTP mapping, rendering and failure exits |

The packaged CLI passed 5 employee, 4 availability, 5 shift, 5 scheduling and 3 report operations plus health. The shift began on Sunday at 16:00 UTC, Monday midnight in Shanghai. Failed replacement and protected edits preserved the assignment. Successful replacement retained its ID. After stopping the server the CLI returned 5 with empty stdout. Restarting the same database restored the replacement, 0 and 120 minutes, and one vacancy. Two concurrent HTTP confirmations for one place returned 201 and 409 with exactly one persisted winner.

JUnit separately exercised concurrent overlapping shifts for one worker, concurrent partial updates, and a SQLite AFTER UPDATE trigger that fails after the assignment write. The latter returned a sanitized 500, preserved the original row and allowed subsequent cancellation. Repository tests also injected rollback failure and checked the reopened database.

## Compatibility and limits

Both ZIPs and TARs contain Windows and POSIX launchers. TAR executable modes were 0755. Git Bash `sh -n` passed for gradlew and both generated scripts. ZIP launchers under Git Bash returned 0 for client help and 1 for invalid server port. The wrapper is tracked as 100644, so use `sh gradlew` or run `chmod +x gradlew` once. No WSL distribution was installed. Native Linux execution remains pending in the CI matrix. Docker and release publishing were not run. Concurrency covers one server per database. The server emits SLF4J no-provider warnings on stderr.

TAR SHA-256 for this run

- client `AB7EF25D68DE2559635660DF124B11234EE615519E9E58EEAA6D0249C9A76E9B`
- server `C1D77C6D8E4F0F0DD897420FB71D67E0F25C311565C0C942DC3769085BD3DA5F`

## Windows build transcript

```text
> Task :detekt NO-SOURCE
> Task :domain:clean
> Task :domain:checkKotlinGradlePluginConfigurationErrors SKIPPED
> Task :domain:processResources NO-SOURCE
> Task :domain:processTestResources NO-SOURCE
> Task :shared:clean
> Task :shared:checkKotlinGradlePluginConfigurationErrors SKIPPED
> Task :client:clean
> Task :client:checkKotlinGradlePluginConfigurationErrors SKIPPED
> Task :client:processResources NO-SOURCE
> Task :client:processTestResources NO-SOURCE
> Task :server:clean
> Task :clean
> Task :server:checkKotlinGradlePluginConfigurationErrors SKIPPED
> Task :server:processResources NO-SOURCE
> Task :server:processTestResources NO-SOURCE
> Task :shared:processResources NO-SOURCE
> Task :shared:processTestResources NO-SOURCE
> Task :domain:detekt
> Task :shared:detekt
> Task :client:detekt
> Task :server:detekt
> Task :shared:compileKotlin
> Task :shared:compileJava NO-SOURCE
> Task :shared:classes UP-TO-DATE
> Task :shared:jar
> Task :shared:assemble
> Task :shared:compileTestKotlin
> Task :shared:compileTestJava NO-SOURCE
> Task :shared:testClasses UP-TO-DATE
> Task :domain:compileKotlin
> Task :domain:compileJava NO-SOURCE
> Task :domain:classes UP-TO-DATE
> Task :domain:jar
> Task :domain:assemble
> Task :domain:compileTestKotlin
> Task :domain:compileTestJava NO-SOURCE
> Task :domain:testClasses UP-TO-DATE
> Task :client:compileKotlin
> Task :client:compileJava NO-SOURCE
> Task :client:classes UP-TO-DATE
> Task :client:jar
> Task :shared:test
> Task :shared:check
> Task :shared:build
> Task :client:startScripts
> Task :client:distTar
> Task :server:compileKotlin
> Task :server:compileJava NO-SOURCE
> Task :server:classes UP-TO-DATE
> Task :server:jar
> Task :client:distZip
> Task :client:assemble
> Task :server:startScripts
> Task :domain:test
> Task :domain:check
> Task :domain:build
> Task :shared:jacocoTestReport
> Task :server:distTar
> Task :domain:jacocoTestReport
> Task :client:compileTestKotlin
> Task :client:compileTestJava NO-SOURCE
> Task :client:testClasses UP-TO-DATE
> Task :server:distZip
> Task :server:assemble
> Task :server:compileTestKotlin
> Task :server:compileTestJava NO-SOURCE
> Task :server:testClasses UP-TO-DATE
> Task :client:test
> Task :client:check
> Task :client:build
> Task :client:jacocoTestReport
> Task :server:test
> Task :server:check
> Task :server:build
> Task :build
> Task :server:jacocoTestReport
> Task :jacocoRootReport
> Task :check

BUILD SUCCESSFUL in 36s
34 actionable tasks: 34 executed
```

## Packaged acceptance transcript

```text
SLF4J(W): No SLF4J providers were found.
SLF4J(W): Defaulting to no-operation (NOP) logger implementation
SLF4J(W): See https://www.slf4j.org/codes.html#noProviders for further details.
health {"status":"ok","service":"shiftplan-server"}
employee get exit 1 INVALID_REQUEST
unknown 404 RESOURCE_NOT_FOUND
employees 415 INVALID_REQUEST
shifts 400 INVALID_REQUEST
employee create {"id":"fde229ff-84c7-4617-b290-3650f2f74545","displayName":"Ava","roleIds":["cook"],"active":true,"maxWeeklyMinutes":120}
employee create {"id":"47c71fb2-bec1-4720-b8b3-1d73aca74d5a","displayName":"Bo","roleIds":["cook"],"active":true,"maxWeeklyMinutes":120}
employee update {"id":"fde229ff-84c7-4617-b290-3650f2f74545","displayName":"AvaChen","roleIds":["cook"],"active":true,"maxWeeklyMinutes":120}
employee get {"id":"fde229ff-84c7-4617-b290-3650f2f74545","displayName":"AvaChen","roleIds":["cook"],"active":true,"maxWeeklyMinutes":120}
employee list [{"id":"47c71fb2-bec1-4720-b8b3-1d73aca74d5a","displayName":"Bo","roleIds":["cook"],"active":true,"maxWeeklyMinutes":120},{"id":"fde229ff-84c7-4617-b290-3650f2f74545","displayName":"AvaChen","roleIds":["cook"],"active":true,"maxWeeklyMinutes":120}]
availability create {"id":"882d0490-148e-4e7d-b5b7-74a42f175d1d","employeeId":"fde229ff-84c7-4617-b290-3650f2f74545","startsAt":"2099-01-04T16:00:00Z","endsAt":"2099-01-04T18:00:00Z"}
availability update {"id":"882d0490-148e-4e7d-b5b7-74a42f175d1d","employeeId":"fde229ff-84c7-4617-b290-3650f2f74545","startsAt":"2099-01-04T16:00:00Z","endsAt":"2099-01-04T19:00:00Z"}
availability list [{"id":"882d0490-148e-4e7d-b5b7-74a42f175d1d","employeeId":"fde229ff-84c7-4617-b290-3650f2f74545","startsAt":"2099-01-04T16:00:00Z","endsAt":"2099-01-04T19:00:00Z"}]
shift create {"id":"bbd23ca2-a830-4b97-96ed-82cf306b4771","requiredRoleId":"cook","startsAt":"2099-01-04T16:00:00Z","endsAt":"2099-01-04T18:00:00Z","requiredHeadcount":1}
shift update {"id":"bbd23ca2-a830-4b97-96ed-82cf306b4771","requiredRoleId":"cook","startsAt":"2099-01-04T16:00:00Z","endsAt":"2099-01-04T18:00:00Z","requiredHeadcount":2}
shift list [{"id":"bbd23ca2-a830-4b97-96ed-82cf306b4771","requiredRoleId":"cook","startsAt":"2099-01-04T16:00:00Z","endsAt":"2099-01-04T18:00:00Z","requiredHeadcount":2}]
shift get {"id":"bbd23ca2-a830-4b97-96ed-82cf306b4771","requiredRoleId":"cook","startsAt":"2099-01-04T16:00:00Z","endsAt":"2099-01-04T18:00:00Z","requiredHeadcount":2}
schedule recommend {"shiftId":"bbd23ca2-a830-4b97-96ed-82cf306b4771","candidates":[{"employeeId":"fde229ff-84c7-4617-b290-3650f2f74545","assignedMinutesInWeek":0,"rank":1}]}
schedule list []
schedule confirm {"id":"b78d7c53-3ca2-45a8-84fc-b00b2fc2b71b","shiftId":"bbd23ca2-a830-4b97-96ed-82cf306b4771","employeeId":"fde229ff-84c7-4617-b290-3650f2f74545"}
schedule replace exit 4 SCHEDULING_CONFLICT
availability update exit 4 SCHEDULING_CONFLICT
employee update exit 4 SCHEDULING_CONFLICT
shift update exit 4 SCHEDULING_CONFLICT
availability delete exit 4 SCHEDULING_CONFLICT
employee delete exit 4 RESOURCE_IN_USE
shift delete exit 4 RESOURCE_IN_USE
schedule list [{"id":"b78d7c53-3ca2-45a8-84fc-b00b2fc2b71b","shiftId":"bbd23ca2-a830-4b97-96ed-82cf306b4771","employeeId":"fde229ff-84c7-4617-b290-3650f2f74545"}]
availability create {"id":"b694a08b-67ca-4290-866a-3e06d133889b","employeeId":"47c71fb2-bec1-4720-b8b3-1d73aca74d5a","startsAt":"2099-01-04T16:00:00Z","endsAt":"2099-01-04T18:00:00Z"}
schedule replace {"id":"b78d7c53-3ca2-45a8-84fc-b00b2fc2b71b","shiftId":"bbd23ca2-a830-4b97-96ed-82cf306b4771","employeeId":"47c71fb2-bec1-4720-b8b3-1d73aca74d5a"}
employee list exit 5 Cannot reach ShiftPlan
SLF4J(W): No SLF4J providers were found.
SLF4J(W): Defaulting to no-operation (NOP) logger implementation
SLF4J(W): See https://www.slf4j.org/codes.html#noProviders for further details.
schedule list [{"id":"b78d7c53-3ca2-45a8-84fc-b00b2fc2b71b","shiftId":"bbd23ca2-a830-4b97-96ed-82cf306b4771","employeeId":"47c71fb2-bec1-4720-b8b3-1d73aca74d5a"}]
report weekly-schedule {"weekStart":"2099-01-05","timeZone":"Asia/Shanghai","shifts":[{"shift":{"id":"bbd23ca2-a830-4b97-96ed-82cf306b4771","requiredRoleId":"cook","startsAt":"2099-01-04T16:00:00Z","endsAt":"2099-01-04T18:00:00Z","requiredHeadcount":2},"assignments":[{"id":"b78d7c53-3ca2-45a8-84fc-b00b2fc2b71b","shiftId":"bbd23ca2-a830-4b97-96ed-82cf306b4771","employeeId":"47c71fb2-bec1-4720-b8b3-1d73aca74d5a"}]}]}
report weekly-hours {"weekStart":"2099-01-05","timeZone":"Asia/Shanghai","employees":[{"employeeId":"47c71fb2-bec1-4720-b8b3-1d73aca74d5a","assignedMinutes":120},{"employeeId":"fde229ff-84c7-4617-b290-3650f2f74545","assignedMinutes":0}]}
report unfilled-shifts {"weekStart":"2099-01-05","timeZone":"Asia/Shanghai","shifts":[{"shiftId":"bbd23ca2-a830-4b97-96ed-82cf306b4771","requiredRoleId":"cook","startsAt":"2099-01-04T16:00:00Z","endsAt":"2099-01-04T18:00:00Z","unfilledHeadcount":1}]}
schedule cancel {"message":"Cancelled assignment b78d7c53-3ca2-45a8-84fc-b00b2fc2b71b."}
schedule cancel exit 3 RESOURCE_NOT_FOUND
shift update {"id":"bbd23ca2-a830-4b97-96ed-82cf306b4771","requiredRoleId":"cook","startsAt":"2099-01-04T16:00:00Z","endsAt":"2099-01-04T18:00:00Z","requiredHeadcount":1}
schedule list [{"id":"056e1299-53f8-448c-9688-c4b73d39ccc4","shiftId":"bbd23ca2-a830-4b97-96ed-82cf306b4771","employeeId":"fde229ff-84c7-4617-b290-3650f2f74545"}]
Concurrent confirmations [ 201, 409 ]
schedule cancel {"message":"Cancelled assignment 056e1299-53f8-448c-9688-c4b73d39ccc4."}
shift delete {"message":"Deleted shift bbd23ca2-a830-4b97-96ed-82cf306b4771."}
availability delete {"message":"Deleted availability 882d0490-148e-4e7d-b5b7-74a42f175d1d."}
employee delete {"message":"Deleted employee fde229ff-84c7-4617-b290-3650f2f74545."}
employee delete {"message":"Deleted employee 47c71fb2-bec1-4720-b8b3-1d73aca74d5a."}
employee list []
PASS win32 22 operations
```
