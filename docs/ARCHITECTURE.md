# ShiftPlan architecture

## Module boundaries

ShiftPlan is a Gradle multi-project monorepo with four production modules:

| Module | Owns | May depend on |
| --- | --- | --- |
| `shared` | Serializable public models, request/response DTOs, identifiers, and API error codes | Kotlin/JVM and kotlinx.serialization only |
| `domain` | Scheduling policy and domain decisions | `shared` |
| `server` | Ktor transport, request validation/orchestration, and SQLite persistence | `domain`, `shared` |
| `client` | Clikt command-line interaction and HTTP calls | `shared` |

The dependency graph is `domain -> shared`, `server -> domain + shared`, and `client -> shared`. The domain layer must not depend on Ktor, SQLite, or CLI libraries. The client must not connect to SQLite or reimplement scheduling rules.

## Public contract ownership

`shared` is the source of truth for JSON field names, identifiers, request and response shapes, timestamps, and API error codes. `docs/API_CONTRACT.md` defines routes and HTTP behavior; `docs/BUSINESS_RULES.md` defines scheduling semantics. Implementations should conform to these documents rather than duplicate or reinterpret the rules.

Changes to shared contracts are cross-team changes: the architecture owner coordinates the model and rule decision, the server/API owner checks HTTP and persistence consequences, and the client owner checks serialization and CLI consumption before the contract is considered stable.

The v1 contract uses server-generated UUID identifiers represented as strings. All transport timestamps use `UtcInstant`, serialized as ISO-8601 UTC strings ending in `Z`. The server's configured IANA business time zone determines ISO week boundaries; it defaults to UTC when not configured. Reports echo the effective time zone.

## Request flow

The CLI sends HTTP requests to the Ktor server. The server deserializes shared DTOs, coordinates domain decisions and repository operations, and serializes shared response DTOs. SQLite details remain in `server` and never appear in shared contracts.

## Delivery constraints

Use Kotlin/JVM, JDK 21, Gradle Kotlin DSL and the checked-in Wrapper. Keep the four-module structure and pinned dependency versions. Run JUnit 5, JaCoCo, and Detekt quality tasks; do not weaken gates to hide failures. Phase 2 defines contracts and tests only: it does not implement persistence, business algorithms, REST route handlers, or CLI workflows.
