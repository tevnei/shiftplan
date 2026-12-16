# ShiftPlan

ShiftPlan is a rule-driven staff scheduling system for small teams such as cafés and local shops. This repository is the NUIST–SETU Software Development Tools CA2 team project.

## Project scope

The system focuses on staff and availability management, shift management, rule-driven staff recommendations and conflict checks, schedule confirmation and changes, and weekly/hour reports. It is an assistive scheduler rather than a global optimiser. The project does not include AI models, web or mobile clients, payroll, or complex permission systems.

## Architecture and public contract

The monorepo contains four Gradle modules:

| Module | Responsibility | Dependencies |
| --- | --- | --- |
| `shared` | Shared models and API contracts | — |
| `domain` | Scheduling rules and domain logic | `shared` |
| `server` | Ktor REST API and persistence boundary | `domain`, `shared` |
| `client` | Clikt CLI and HTTP client | `shared` |

The domain module stays independent of Ktor, SQLite, and CLI concerns. The [server](server/README.md) exposes `GET /health` and 22 v1 operations. The [CLI user guide](client/README.md) covers installation, command syntax, a scheduling example and exit codes. See [Architecture](docs/ARCHITECTURE.md), [REST API contract](docs/API_CONTRACT.md), [Business rules](docs/BUSINESS_RULES.md), and the [domain engine integration guide](docs/DOMAIN_SCHEDULING.md).

## Requirements

- JDK 21
- Gradle Wrapper (no global Gradle installation required)

The Gradle Wrapper distribution is pinned to Gradle 8.14 in `gradle/wrapper/gradle-wrapper.properties`. Kotlin plugin versions are pinned to 2.2.21, Ktor to 3.2.3, Detekt to 1.23.8, JUnit 5 to 5.10.0, and JaCoCo to 0.8.13.

## Build and run

```shell
chmod +x gradlew
./gradlew clean check
./gradlew :server:run
```

Keep the server running and use a second terminal for the CLI.

```shell
./gradlew :client:run --args="--help"
./gradlew :client:run --args="employee list"
```

PowerShell validation on Windows:

```powershell
$env:JAVA_HOME = 'C:\path\to\your\jdk-21'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
java -version
.\gradlew.bat clean check --no-daemon
```

These environment assignments apply only to the current PowerShell process.

On Windows, use `gradlew.bat` in place of `./gradlew`. The server listens on port 8080 by default; set `SHIFTPLAN_PORT` to override it. The CLI accepts `--server http://host:port`.

## System acceptance

With JDK 21, Node.js 22 or 24 and tar on PATH, run `./gradlew clean check build` (Windows PowerShell uses `.\gradlew.bat clean check build`), then `node scripts/acceptance.mjs` from the repository root. The Node script uses only built-in modules. It extracts the client and server TARs to a temporary directory, exercises all 22 commands against a local server, restarts it with the same temporary database and checks concurrent confirmations. See the [Phase 4 results](docs/PHASE4.md).

## Docker

Build the server TAR first or place the verified release TAR in `server/build/distributions/`. Use the matching source revision. See [deployment, backup and rollback](docs/DEPLOYMENT.md).

```shell
sh gradlew clean check :server:distTar
docker compose -p shiftplan up --build --wait
```

## Quality and delivery

The [Phase 5 report](docs/phase5/README.md) records per-module JaCoCo instruction and branch gates, baseline and final counters, and JFR measurements. Each module's `check` depends on `jacocoTestCoverageVerification`. The CI matrix feeds the `ShiftPlan quality gates` status check. Run `sh gradlew :server:profileScheduling` followed by `node scripts/profile-summary.mjs local` with JAVA_HOME set to JDK 21 for a local scheduling profile.

`check` runs JUnit 5, JaCoCo verification and Detekt. [VERSION](VERSION) sets the client and server versions. Only a matching version tag push can publish the verified [Docker image archive](docs/DEPLOYMENT.md#load-the-server-image), TARs, ZIPs, SHA-256 manifest and [release notes](CHANGELOG.md) after both platforms pass. See the [Phase 6 evidence](docs/PHASE6.md).

## Team responsibilities

- **tevnei (50%)**: architecture, shared models, scheduling algorithm, business rules, Gradle, CI/CD, quality gates, Docker, profiling, integration, and releases.
- **yumiko1113 (25%)**: REST API, SQLite persistence, server tests, and API documentation.
- **zhouhangyu1234 (25%)**: CLI, HTTP communication, terminal interaction, client tests, and user guide.

These percentages describe planned workload; actual contributions are determined by delivered work.

## Technical references

- Shared data and HTTP implementation use [Kotlin serialization](https://kotlinlang.org/docs/serialization.html), [Ktor content negotiation](https://ktor.io/docs/server-serialization.html), [Clikt](https://ajalt.github.io/clikt/) and [Xerial SQLite JDBC](https://github.com/xerial/sqlite-jdbc).
- Build and analysis references include the [Gradle Application plugin](https://docs.gradle.org/8.14/userguide/application_plugin.html), [JUnit 5 guide](https://junit.org/junit5/docs/5.10.0/user-guide/), [JaCoCo counters](https://www.jacoco.org/jacoco/trunk/doc/counters.html), [Detekt](https://detekt.dev/) and [JDK 21 Flight Recorder](https://docs.oracle.com/en/java/javase/21/docs/specs/man/jfr.html).
- Delivery uses [Docker image save](https://docs.docker.com/reference/cli/docker/image/save/) and [GitHub Actions](https://docs.github.com/en/actions). See the [workflow](.github/workflows/ci.yml) for the actual publication conditions.

## Generative AI disclosure

OpenAI Codex assisted with implementation, testing, profiling and optimization, release scripts and documentation. In Phase 6.1 it generated changes to shared timestamp validation, server scheduling and JSON handling, client and server tests, packaging and documentation. It ran local checks and corrected issues including a missing Kotlin import. The [development log](docs/DEVELOPMENT_LOG.md) distinguishes local evidence from remote runs. The user supplied the audit and remediation priorities. Individual authorship, understanding and independent human review require confirmation by the contributors. Automated checks do not establish those claims.

## Development records

Record work in `docs/DEVELOPMENT_LOG.md` using the team conventions in `docs/DEVELOPMENT_GUIDELINES.md`. Keep entries factual: describe changes, checks actually run and their results, and known blockers. Do not record planned or unexecuted checks as completed work.
