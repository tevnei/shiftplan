# ShiftPlan CLI user guide

Use the CLI to manage employees, availability and shifts, then recommend and confirm staff. The [server](../server/README.md) owns all scheduling decisions and stored data. Each invocation makes one HTTP request. Help and local argument errors work offline.

## Start here

Use JDK 21. On a fresh Linux or macOS checkout, run `chmod +x gradlew` once. From the repository root, start the server in one terminal and leave it running.

```powershell
.\gradlew.bat :server:run
```

In another PowerShell terminal, install the local client and check connectivity.

```powershell
.\gradlew.bat :client:installDist
$cli = ".\client\build\install\client\bin\client.bat"
& $cli --help
& $cli
& $cli employee list
& $cli schedule confirm --help
```

On Linux or macOS use `./gradlew :server:run` and `./gradlew :client:installDist`, then run `./client/build/install/client/bin/client --help`. A release ZIP includes the same launchers under `bin/`. Keep the adjacent `lib/` directory. Clikt identifies the program as `shiftplan` in help. The distribution launcher is named `client`.

Run without a subcommand to check `/health`. The default server is `http://localhost:8080`. Place global options before the group.

```powershell
& $cli --server http://localhost:8080 --json employee list --active true
```

Supply the server base URL without `/api/v1`, credentials, a query or a fragment. The client appends the API path and does not follow redirects. Use the launcher directly for scripts that rely on exit codes or JSON. Gradle adds its own output and exit status.

## Walk through one shift

Use a fresh development server with the default UTC time zone. These commands create persistent records. Run each step after the previous one succeeds. Use real IDs from the responses when working with your own data.

```powershell
$employee = & $cli --json employee create --name "Ava Chen" --role cook --max-weekly-minutes 600 | ConvertFrom-Json
$range = @("--from", "2030-01-07T09:00:00Z", "--to", "2030-01-07T13:00:00Z")
$window = & $cli --json availability create $employee.id @range | ConvertFrom-Json
$shift = & $cli --json shift create --role cook --headcount 2 @range | ConvertFrom-Json
& $cli schedule recommend $shift.id --limit 5
$assignment = & $cli --json schedule confirm $shift.id $employee.id | ConvertFrom-Json
& $cli report weekly-schedule --week-start 2030-01-07
& $cli report weekly-hours --week-start 2030-01-07
& $cli report unfilled-shifts --week-start 2030-01-07
```

Expect one of two places filled, 240 assigned minutes for Ava and one open place. Recommendations reserve nothing. The server checks eligibility again on confirmation and replacement. To replace Ava, first create another eligible employee and availability covering the shift. Run `schedule replace` with the assignment ID and the new employee ID. A successful replacement retains the assignment ID.

Finish this example before the shift ends. Once an ended shift has a confirmation, editing it, adding another confirmation, replacing or cancelling returns exit code 4. Deactivation preserves existing assignments and prevents retiming them or changing their role.

To remove only the records created above, cancel the assignment before deleting the shift or employee. These operations take effect immediately.

```powershell
& $cli schedule cancel $assignment.id
& $cli shift delete $shift.id
& $cli availability delete $employee.id $window.id
& $cli employee delete $employee.id
```

## Command reference

Append these arguments to the launcher. Uppercase words are placeholders. Brackets mark optional arguments. Replace `RANGE` with `--from START --to END` and `WEEK` with `--week-start YYYY-MM-DD`. Use `--help` after any group or command.

| Arguments | Effect |
| --- | --- |
| `employee list [--active BOOL] [--role ROLE]` | Filter by status and exact role. |
| `employee get EMPLOYEE_ID` | Show one employee. |
| `employee create --name NAME --max-weekly-minutes N [--role ROLE]` | Create an active employee. Repeat the role option for multiple roles. |
| `employee update EMPLOYEE_ID [--name NAME] [--active BOOL] [--max-weekly-minutes N] [--role ROLE] [--clear-roles]` | Supplied roles replace the set. Use `--clear-roles` alone to remove all roles. |
| `employee delete EMPLOYEE_ID` | Delete an employee with no assignments. |
| `availability list EMPLOYEE_ID RANGE` | Show overlapping intervals. |
| `availability create EMPLOYEE_ID RANGE` | Add one interval. |
| `availability update EMPLOYEE_ID AVAILABILITY_ID [--from START] [--to END]` | Change either boundary or both. |
| `availability delete EMPLOYEE_ID AVAILABILITY_ID` | Remove one interval. |
| `shift list RANGE` | List overlapping shifts. |
| `shift get SHIFT_ID` | Show one shift. |
| `shift create --role ROLE RANGE [--headcount N]` | Create a shift. Headcount defaults to 1. |
| `shift update SHIFT_ID [--role ROLE] [--from START] [--to END] [--headcount N]` | Change selected fields. |
| `shift delete SHIFT_ID` | Delete an unassigned shift. |
| `schedule recommend SHIFT_ID [--limit N]` | Show eligible employees in server rank order. Limit 1–100, default 5. |
| `schedule confirm SHIFT_ID EMPLOYEE_ID` | Confirm one place and return its assignment ID. |
| `schedule list WEEK [--employee EMPLOYEE_ID]` | Find assignment IDs for the week. |
| `schedule replace ASSIGNMENT_ID NEW_EMPLOYEE_ID` | Change the assignee atomically. |
| `schedule cancel ASSIGNMENT_ID` | Delete one assignment. |
| `report weekly-schedule WEEK` | Show shifts, filled places and employee IDs. |
| `report weekly-hours WEEK` | Include active employees (even at zero) and inactive employees with ended work that week. |
| `report unfilled-shifts WEEK` | Show remaining places and their total. |

Use UUIDs returned by the server. Roles are lowercase slugs such as `line-cook`. Weekly limits are 1–2400 minutes. Use `true` or `false` for BOOL. Updates require at least one field. Omitted fields stay unchanged.

Times must end in `Z` and fall on whole UTC minutes. The start is inclusive and the end exclusive. The business week starts on Monday in the server's configured time zone. Tables label UTC timestamps separately from the report zone. See [business rules](../docs/BUSINESS_RULES.md) and [v1 payloads](../docs/API_CONTRACT.md).

## Output and troubleshooting

Success goes to stdout. The default view shows tables or a short confirmation. Use `--json` for complete DTOs, including IDs that wrap in a narrow terminal. Successful deletes and cancellations return a JSON object with a `message` field in this mode. Errors stay on stderr. Read `$LASTEXITCODE` immediately in PowerShell or `$?` in a POSIX shell.

| Exit | Meaning | Next step |
| --- | --- | --- |
| 0 | Success, help or empty results | Check filters if no rows match. |
| 1 | Invalid arguments or HTTP 400 | Review command help, UUIDs, role spelling, UTC timestamps and Monday dates. |
| 3 | HTTP 404 | List the resource again and verify ownership of availability intervals. |
| 4 | HTTP 409 | Read the conflict details. Refresh assignments before replacing or cancelling. Deactivate employees to preserve history. |
| 5 | Network error or timeout | Check the address, server and network. After a failed write, read current state before retrying. |
| 6 | Unexpected response or other HTTP error | Verify the base URL and server version. Include the request ID when reporting a problem. |

The request timeout is 15 seconds. The client does not automatically retry writes. Use a trusted server. The v1 API has no authentication.
