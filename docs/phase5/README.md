# Phase 5 · Quality gates and performance profiling

2026-12-15 · tevnei · `feature/quality-performance` · baseline `a7423fd` · Issues #4 and #6. Both issue lookups returned 404. The supplied scope and repository contracts defined the checks.

## Coverage

All percentages use module-wide JaCoCo 0.8.13 covered ratios from the same JDK 21 Gradle build. Each pair gives instructions / branches. No exclusions or package filters were added. See [raw counters, gate failure and final build](verification.txt).

| Module | Before % | After % | Enforced minimum % | JUnit tests |
| --- | --- | --- | --- | ---: |
| Shared | 76.020 / 50.562 | 90.895 / 85.393 | 90 / 80 | 13 |
| Domain | 95.299 / 78.571 | 98.750 / 96.154 | 95 / 85 | 14 |
| Server | 81.206 / 56.750 | 93.552 / 83.750 | 90 / 80 | 28 |
| Client | 98.201 / 82.258 | 98.201 / 82.258 | 98.201 / 82.258 | 31 |

- Shared tests cover missing required fields, default and explicit PATCH encodings, UTC failures and cross-report IDs, times and headcounts.
- Domain tests compare recommendations against individual validation and check weekly ranking, capacity, inactive employees, invalid intervals and nested availability.
- Server tests exercise missing resources, validation, asynchronous request and response delivery, week boundaries, replacement, ownership, SQL error mapping and nested transaction rejection. The test host suspends its receive and send pipelines to exercise coroutine resumption. Existing synchronous CRUD tests remain in place.
- Client floors use the baseline ratios truncated to five decimals. Covered counts stayed at 4641/4726 instructions and 102/124 branches.

Run `sh gradlew clean check build --rerun-tasks --no-build-cache --console=plain --continue`, then `node scripts/acceptance.mjs`. Use `.\gradlew.bat` instead of `sh gradlew` in PowerShell. The root check runs each module's tests, Detekt, report and verification tasks. An intermediate build failed for low Shared and Server coverage. The final build ran all 38 tasks, with 86 tests and zero failures, errors or skips. [Packaged CLI output](acceptance.txt) records the Windows regression run.

CI runs the matrix on pushes, pull requests to main and merge groups. The stable **ShiftPlan quality gates** job requires the full matrix to succeed, including packaged acceptance. Its shell predicate returned 0 for success and 1 for failure, skipped and cancelled locally. The repository ruleset must require that check to enforce a merge block. Remote settings and hosted runs were not verified.

## Recommendation workload

The [Kotlin driver](../../server/src/test/kotlin/com/tevnei/shiftplan/server/SchedulingProfile.kt) runs outside JUnit in a separate JVM. Windows, AMD Ryzen AI 7 H 350, OpenJDK 21.0.2, G1, fixed 512 MiB heap, UTC, fresh file-backed SQLite per run. Each of 400 active cooks has one 08:00–10:00 availability and one distinct assigned 08:00–09:00 shift. A 401st shift needs one cook at 09:00–10:00. The driver verifies the top 20 IDs, 60-minute workloads and ranks on every recommendation.

Each variant used one fresh JVM, 30 warmups per case, then seven rounds of ten calls per case in fixed domain, SQLite, service order under JFR profile settings. Each CSV entry is total elapsed nanoseconds for ten calls. The table uses the median of all seven batch means, including the slower first round.

| Case | Before ms/call | After ms/call | Observed change |
| --- | ---: | ---: | --- |
| Engine on an existing snapshot | 36.43261 | 3.30940 | 11.01× faster |
| Read and materialize four SQLite lists | 8.17534 | 10.35298 | 26.6% slower |
| SchedulingService.recommend including SQLite | 45.03256 | 10.52237 | 4.28× faster |

[Before CSV](before.csv) · [After CSV](after.csv) · [JFR frame counts](profile.txt)

Of 250 baseline execution samples across the three cases, the nearest project frames included assignment validation (44), conflict checks (43), weekly validation (33) and ranking minutes (23). The engine rebuilt shift maps and scanned other employees' assignments and availability for each candidate. The new path checks overall capacity once, groups jobs and windows by employee, and indexes shifts once per request. It passes only the candidate's records to the existing validator. Week checks compare instants against the already resolved half-open local week. No cache survives a call. Confirmation and replacement still validate the full transactional snapshot.

Afterwards, 21 of 36 samples had shift, availability or employee row mapping as the nearest project frame. The snapshot uses four ordered reads, including timestamp parsing and role decoding. No SQL change was made. The data does not isolate query execution from decoding. The separate snapshot benchmark worsened, so no database speedup is claimed. JIT and recording startup are visible in the early batches. These are single-threaded measurements on one synthetic workload, with a small post-change sample count. They do not measure HTTP latency, tail latency or production throughput.

## Reproduce the profile

Set JAVA_HOME to JDK 21. From the Phase 5 root run the following with Git Bash or another POSIX shell. The baseline uses the old production tree plus only the benchmark driver and its Gradle task. The temporary extraction uses a new directory.

```sh
set -eu
mkdir -p .gradle/profiles
base=$(mktemp -d .gradle/phase5-base.XXXXXX)
git archive a7423fd | tar -xf - -C "$base"
driver=server/src/test/kotlin/com/tevnei/shiftplan/server/SchedulingProfile.kt
cp "$driver" "$base/$driver"
cp server/build.gradle.kts "$base/server/build.gradle.kts"
(cd "$base" && sh gradlew :server:profileScheduling -PprofileName=before)
cp "$base"/.gradle/profiles/before.* .gradle/profiles/
sh gradlew :server:profileScheduling -PprofileName=after
node scripts/profile-summary.mjs before after
```

The recorded runs used the Windows wrapper before and after the domain change with the same driver. [Summary script](../../scripts/profile-summary.mjs) reads JDK jfr JSON and counts the nearest project frame for each execution sample. Original recordings remain locally under ignored `.gradle/profiles/` because they may contain host metadata. Reusing the same profile names overwrites local recordings. Archived CSVs and summaries are independent of Gradle clean.

| JFR recording | SHA-256 |
| --- | --- |
| before.jfr | `8CBCDCDE8CFEA28850CCA119193530C957E5C9E90E98FEC2D28CD58A836FE8BB` |
| after.jfr | `D68CA56C8E31D45FEC0986F5A271085887A2959E88C57C230ADA7600C140B4E7` |
