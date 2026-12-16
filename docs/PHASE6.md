# Phase 6 · Release engineering · v1.0.0

2026-12-16 · tevnei · feature/release-engineering · base 1b8edd3. Issue #7 returned 404 via GitHub. The requested release checklist governed this run. No tag or release was created.

## Recovery and verification

The interrupted session left VERSION, Gradle archive settings, Dockerfile, Compose and a build context allowlist. Gradle's daemon log for this checkout recorded BUILD SUCCESSFUL in 2m 49s with 38 tasks executed. Four coverage verification markers and four archives were present. The Java processes were Gradle and Kotlin daemons. No ShiftPlan container or volume existed. The pinned Temurin image was already local.

The recovery build included both installation trees. A separate hash comparison checked the outputs against the preserved archives.

```powershell
.\gradlew.bat clean check build :client:installDist :server:installDist --console=plain --continue
```

The build and subsequent SHA-256 comparison passed. All four rebuilt archives matched byte for byte on this Windows installation. This does not establish cross-platform byte identity. JUnit XML showed zero failures, errors and skips. Detekt XML contained no issues. All four JaCoCo verification tasks executed. Client test, report and Detekt results came from cache in the second build.

| Module | JUnit | Instruction % | Branch % |
| --- | ---: | ---: | ---: |
| Shared | 13 | 90.895 | 85.393 |
| Domain | 14 | 98.750 | 96.154 |
| Server | 28 | 93.552 | 83.750 |
| Client | 31 | 98.201 | 82.258 |

## Packaged workflows

[Full acceptance transcripts](phase6/acceptance.txt) cover both runs. Windows ZIP client and server passed 22/22 with a process restart. The TAR client and Linux server passed 22/22 under Docker Desktop Compose v5.6.1. Both saw exit 5 offline and HTTP 201/409 when two workers competed for one slot.

The first container attempt exposed incorrect casing of the Docker inspect Type field in the test. The second restored the assignment but encountered ECONNRESET on concurrent requests after recreation. The script now closes the probe connections before restarting, with no write retry. The complete rerun passed.

- Container `5c55b9615d5f` was replaced by `8d54a6644c24`. Both were healthy, configured as 10001:10001 with read-only root, and used the same writable named volume. The runtime UID and nonempty SQLite file were checked before stopping.
- Assignment `e8fc50e0-ba85-4715-a4db-de90c7040704` retained the replacement employee, 120 minutes and one vacancy after recreation. The original employee had zero assigned minutes.
- Each disposable project's logs recorded removal of its container, network, image and volume. A final inventory showed no test project, volume or image. No global prune was run.
- A separate offline Linux Temurin container ran the client TAR launcher with `--help` as UID 10001. Native hosted CI, repository protection settings, publication and production restore were not exercised.

## Release controls

`node --test scripts/release.test.mjs` passed. It checked tag mismatch, empty notes, absent archives, successful staging and detection of a changed ZIP. A matching simulated tag environment passed check, stage and verify. Git Bash sha256sum validated the five final entries. SnakeYAML parsed the workflow and the release job's dependency on quality was checked locally. See [deployment and release conditions](DEPLOYMENT.md). Actual tag builds use their own manifest.

```text
ad2222feb974e33aa00b42bbe344609abd6874c833d163b87a8dd2a96fc8858b  client-1.0.0.tar
d28bcb067843e8a6254bac8a81053f0ed37d927212eb3ad31c4b36e5f48fc8a1  client-1.0.0.zip
3d5730be6db15c10a4745633c6f5858d7e8fb4c7c884d3be6ebc5ac8ba65ea95  server-1.0.0.tar
78cc90139a3df5cad83af7a358321d10cb6f34382f0012f16f3528870e243600  server-1.0.0.zip
3bd10ff84c5382e94efccc95276411a6e73b90468637fe21fbf4977d28e4fc58  RELEASE_NOTES.md
```

## Second build transcript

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
> Task :server:clean
> Task :clean
> Task :server:checkKotlinGradlePluginConfigurationErrors SKIPPED
> Task :client:processResources NO-SOURCE
> Task :server:processResources NO-SOURCE
> Task :server:processTestResources NO-SOURCE
> Task :client:processTestResources NO-SOURCE
> Task :client:detekt FROM-CACHE
> Task :shared:compileKotlin FROM-CACHE
> Task :shared:compileJava NO-SOURCE
> Task :shared:processResources NO-SOURCE
> Task :shared:classes UP-TO-DATE
> Task :domain:detekt
> Task :shared:jar
> Task :domain:compileKotlin FROM-CACHE
> Task :domain:compileJava NO-SOURCE
> Task :domain:classes UP-TO-DATE
> Task :domain:jar
> Task :shared:processTestResources NO-SOURCE
> Task :domain:assemble
> Task :client:compileKotlin FROM-CACHE
> Task :client:compileJava NO-SOURCE
> Task :client:classes UP-TO-DATE
> Task :shared:detekt
> Task :shared:assemble
> Task :client:jar
> Task :server:detekt
> Task :client:startScripts
> Task :client:distTar
> Task :domain:compileTestKotlin
> Task :domain:compileTestJava NO-SOURCE
> Task :domain:testClasses UP-TO-DATE
> Task :client:distZip
> Task :client:assemble
> Task :shared:compileTestKotlin
> Task :shared:compileTestJava NO-SOURCE
> Task :shared:testClasses UP-TO-DATE
> Task :client:installDist
> Task :client:compileTestKotlin
> Task :client:compileTestJava NO-SOURCE
> Task :client:testClasses UP-TO-DATE
> Task :client:test FROM-CACHE
> Task :client:jacocoTestReport FROM-CACHE
> Task :client:jacocoTestCoverageVerification
> Task :client:check
> Task :client:build
> Task :server:compileKotlin
> Task :server:compileJava NO-SOURCE
> Task :server:classes UP-TO-DATE
> Task :domain:test
> Task :server:jar
> Task :server:startScripts
> Task :domain:jacocoTestReport
> Task :domain:jacocoTestCoverageVerification
> Task :domain:check
> Task :domain:build
> Task :shared:test
> Task :server:distTar
> Task :shared:jacocoTestReport
> Task :shared:jacocoTestCoverageVerification
> Task :shared:check
> Task :shared:build
> Task :server:distZip
> Task :server:assemble
> Task :server:installDist
> Task :server:compileTestKotlin
> Task :server:compileTestJava NO-SOURCE
> Task :server:testClasses UP-TO-DATE
> Task :server:test
> Task :server:jacocoTestReport
> Task :jacocoRootReport
> Task :server:jacocoTestCoverageVerification
> Task :server:check
> Task :check
> Task :server:build
> Task :build

BUILD SUCCESSFUL in 52s
40 actionable tasks: 34 executed, 6 from cache
```
