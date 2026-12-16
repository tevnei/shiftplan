# ShiftPlan server

## Run

Use JDK 21 and the repository Gradle Wrapper:

```powershell
.\gradlew.bat :server:run
```

The service listens on port `8080` by default. Set `SHIFTPLAN_PORT` to choose a different port. SQLite stores data in `shiftplan.db` in the process working directory by default; set `SHIFTPLAN_DATABASE` to use another database path. Keep database files out of version control.

After a clean build, extract the server TAR or ZIP and keep `bin/` beside `lib/`. Run `bin/server` on Linux or `.\bin\server.bat` in PowerShell. Set `JAVA_HOME` to JDK 21. The server binds all interfaces. An explicitly configured port must be 1–65535. Check `GET /health` before using the CLI. Keep the database path and business zone stable across restarts.

## REST acceptance

The `/api/v1` base path supports employee, availability, and shift CRUD, schedule recommendations and assignment lifecycle operations, and weekly schedule/hours/unfilled-shift reports. JSON request and response types are the shared DTOs. Error responses use the shared `ApiErrorResponse` format. Invalid request bodies and fields return `400 INVALID_REQUEST`; absent resources return `404 RESOURCE_NOT_FOUND`; scheduling-rule failures return `409 SCHEDULING_CONFLICT`; deleting a referenced employee or shift returns `409 RESOURCE_IN_USE`; unexpected failures return `500 INTERNAL_ERROR` without implementation details.

Employee list filters are `active=true|false` and `roleId=<slug>`. Availability and shift lists require UTC `from` and `to` timestamps ending in `Z` with whole-minute precision; returned intervals overlap the half-open query interval. Resource path IDs must be UUIDs.

Set `SHIFTPLAN_TIME_ZONE` to configure the business IANA zone; the default is `UTC`. Recommendation requests do not reserve capacity. Assignment create/replace operations reload and validate the persisted snapshot inside a SQLite transaction. Updates to employees, availability, or shifts are rejected when they would invalidate future confirmed assignments.

### Contract checklist

All paths below are relative to `/api/v1`. See the [v1 contract](../docs/API_CONTRACT.md) for JSON examples and the [business rules](../docs/BUSINESS_RULES.md) for scheduling semantics. GET and PATCH return 200, resource creation returns 201 and DELETE returns 204.

| Resource | Operations | Checks |
| --- | --- | --- |
| `/employees` | GET, POST | Active and exact role filters, nonblank name, 1–2400 minutes |
| `/employees/{employeeId}` | GET, PATCH, DELETE | Empty role set clears qualifications. Deactivation preserves assignments. Referenced employees cannot be deleted. |
| `/employees/{employeeId}/availability` | GET, POST | Existing employee, overlapping intervals for GET |
| `/employees/{employeeId}/availability/{availabilityId}` | PATCH, DELETE | Ownership and gap-free coverage after the change |
| `/shifts` | GET, POST | Overlap query, positive headcount, single business week |
| `/shifts/{shiftId}` | GET, PATCH, DELETE | Confirmed headcount floor, affected employees' assignments, reference protection |
| `/scheduling/recommendations` | POST (200) | Limit 1–100, ascending weekly minutes then employee ID |
| `/assignments` | GET, POST | Monday weekStart and optional employeeId for GET, atomic confirmation for POST |
| `/assignments/{assignmentId}` | PATCH, DELETE | Ended confirmations are locked (409). Replacement keeps the ID. A second cancellation returns 404. |
| `/reports/weekly-schedule` | GET | All shifts and confirmed assignments |
| `/reports/weekly-hours` | GET | Active employees including zero minutes and inactive employees with ended work that week |
| `/reports/unfilled-shifts` | GET | Positive vacancies only |

Reports require a local Monday `weekStart=YYYY-MM-DD` and include the configured zone. A shift may end exactly at the next local Monday boundary. Extending beyond it returns 409 on both create and edit. Null PATCH fields are unchanged. An empty patch returns 400.

### Storage and verification

Run one server instance per database. The application owns one SQLite connection with WAL and foreign keys enabled. Its monitor serializes reads and writes, including the read/merge step of partial updates. Scheduling checks and protected writes share a transaction. Failed rollback closes the connection to prevent an implicit commit. Restart the service after investigating a connection failure.

Scheduling and reports load in-memory snapshots. The concurrency tests cover requests sharing one database instance. Multi-process writers and production load have not been tested.

Run `.\gradlew.bat clean check build` from the project root with JDK 21. Review `server/build/reports/tests/test/index.html` and `server/build/reports/jacoco/test/html/index.html`. Tests use temporary SQLite files. The acceptance suite uses Asia/Shanghai to exercise local week boundaries independently of the host zone.
