# REST API contract — v1

This document and `shared` DTOs define the public contract for the 22 implemented operations. The base path is `/api/v1`. JSON uses UTF-8 and `application/json`. Resource IDs are opaque UUID strings. Timestamps use UTC `Z` format as specified in `BUSINESS_RULES.md`.

## Common behavior

- `GET` reads return `200 OK`; successful creates return `201 Created` and the created resource; successful `PATCH` returns `200 OK` and the updated resource; successful deletes return `204 No Content`.
- JSON requires quoted keys and string values. Unknown keys, trailing commas and missing required fields are rejected. UTC years must be between 0000 and 9999 inclusive for bodies and query bounds.
- The [lifecycle rules](BUSINESS_RULES.md#lifecycle-decisions) apply to shift PATCH and assignment POST, PATCH and DELETE. An ended shift locks on its first confirmation. Further changes return `409 SCHEDULING_CONFLICT` with detail `HISTORICAL_ASSIGNMENT`. Moving confirmed work into the past or changing time or role for inactive assignees also returns 409.
- Invalid JSON, invalid fields, invalid IDs in request bodies, invalid date/time or week parameters return `400 Bad Request` with `INVALID_REQUEST`.
- Missing resources return `404 Not Found` with `RESOURCE_NOT_FOUND`.
- Scheduling-rule failures return `409 Conflict` with `SCHEDULING_CONFLICT`. Deleting a referenced resource returns `409 Conflict` with `RESOURCE_IN_USE`.
- Unexpected server failures return `500 Internal Server Error` with `INTERNAL_ERROR`; implementation details must not be exposed. Authentication is not part of v1.
- Every error response has the same shape: `{"code":"...","message":"...","details":[{"field":"...","message":"..."}],"requestId":"..."}`. `details` is always present and may be empty; a detail's `field` and the response's `requestId` may be omitted. The `code` is an `ApiErrorCode` enum value.
- `PATCH` fields are optional. Omitted or null fields are unchanged; empty `roleIds` is allowed to clear an employee's qualifications, while an empty patch is invalid. A request field that cannot be cleared must be sent with a non-null value.
- List endpoints return JSON arrays (not paginated in v1). Ordering is by stable resource ID unless a route specifies otherwise.
- A malformed UUID in a path parameter returns `400 INVALID_REQUEST`; a well-formed UUID that identifies no resource returns `404 RESOURCE_NOT_FOUND`.

## Employee management

| Method and path | Parameters/body | Success |
| --- | --- | --- |
| `GET /employees` | Optional `active` boolean and `roleId` slug query filters | `200` `Employee[]` |
| `POST /employees` | `CreateEmployeeRequest` | `201` `Employee` |
| `GET /employees/{employeeId}` | UUID path ID | `200` `Employee` |
| `PATCH /employees/{employeeId}` | `UpdateEmployeeRequest` | `200` updated `Employee` |
| `DELETE /employees/{employeeId}` | UUID path ID | `204`; `RESOURCE_IN_USE` if referenced by assignments |

Create request:

```json
{"displayName":"Ava Chen","roleIds":["barista","cashier"],"maxWeeklyMinutes":1200}
```

Response:

```json
{"id":"6b2d3c11-0a8d-4a91-8d71-06d4b59b1e9f","displayName":"Ava Chen","roleIds":["barista","cashier"],"active":true,"maxWeeklyMinutes":1200}
```

For example, `PATCH /employees/6b2d3c11-0a8d-4a91-8d71-06d4b59b1e9f` with `{"active":false}` returns `200` and the updated `Employee`.

## Availability management

| Method and path | Parameters/body | Success |
| --- | --- | --- |
| `GET /employees/{employeeId}/availability` | Required UTC `from` and `to`; returns intervals overlapping `[from,to)` | `200` `Availability[]` |
| `POST /employees/{employeeId}/availability` | `CreateAvailabilityRequest` | `201` `Availability` |
| `PATCH /employees/{employeeId}/availability/{availabilityId}` | `UpdateAvailabilityRequest` | `200` updated `Availability` |
| `DELETE /employees/{employeeId}/availability/{availabilityId}` | UUID path IDs | `204`; `SCHEDULING_CONFLICT` if removing it invalidates a confirmed assignment |

Request and response example:

```json
{"startsAt":"2026-12-14T09:00:00Z","endsAt":"2026-12-14T17:00:00Z"}
```

```json
{"id":"5b779838-716e-4ec0-9a13-8a297137542b","employeeId":"6b2d3c11-0a8d-4a91-8d71-06d4b59b1e9f","startsAt":"2026-12-14T09:00:00Z","endsAt":"2026-12-14T17:00:00Z"}
```

`PATCH` may supply either boundary, for example `{"endsAt":"2026-12-14T18:00:00Z"}`; it returns `200` and the updated `Availability` if no future assignment is invalidated.

## Shift management

| Method and path | Parameters/body | Success |
| --- | --- | --- |
| `GET /shifts` | Required UTC `from` and `to`; returns shifts overlapping `[from,to)` | `200` `Shift[]` |
| `POST /shifts` | `CreateShiftRequest` | `201` `Shift` |
| `GET /shifts/{shiftId}` | UUID path ID | `200` `Shift` |
| `PATCH /shifts/{shiftId}` | `UpdateShiftRequest` | `200` updated `Shift` |
| `DELETE /shifts/{shiftId}` | UUID path ID | `204`; `RESOURCE_IN_USE` if assignments reference it |

Create request:

```json
{"requiredRoleId":"barista","startsAt":"2026-12-14T09:00:00Z","endsAt":"2026-12-14T13:00:00Z","requiredHeadcount":2}
```

The create response is a `Shift` with a generated `id`. A patch such as `{"requiredHeadcount":3}` returns `200` and the updated `Shift`, unless doing so would invalidate an assignment.

Create response example:

```json
{"id":"475c05de-8c07-4af8-beb7-9155f02c60ce","requiredRoleId":"barista","startsAt":"2026-12-14T09:00:00Z","endsAt":"2026-12-14T13:00:00Z","requiredHeadcount":2}
```

## Smart scheduling recommendations

`POST /scheduling/recommendations` accepts `RecommendationRequest` and returns eligible employees ordered by ascending assigned minutes for the shift's business week, then employee ID.

```json
{"shiftId":"475c05de-8c07-4af8-beb7-9155f02c60ce","limit":5}
```

```json
{"shiftId":"475c05de-8c07-4af8-beb7-9155f02c60ce","candidates":[{"employeeId":"6b2d3c11-0a8d-4a91-8d71-06d4b59b1e9f","assignedMinutesInWeek":480,"rank":1}]}
```

Returns `200 OK` with an empty `candidates` list when no employee qualifies. `limit` must be between 1 and 100; invalid values return `400`.

## Schedule confirmation, cancellation, and replacement

| Method and path | Parameters/body | Success |
| --- | --- | --- |
| `GET /assignments` | Required `weekStart` (`YYYY-MM-DD`, Monday); optional `employeeId` | `200` `Assignment[]` |
| `POST /assignments` | `CreateAssignmentRequest`; immediately confirms a place | `201` `Assignment` |
| `PATCH /assignments/{assignmentId}` | `ReplaceAssignmentRequest` | `200` updated `Assignment` |
| `DELETE /assignments/{assignmentId}` | UUID path ID; cancels the assignment | `204` |

Create request and response:

```json
{"shiftId":"475c05de-8c07-4af8-beb7-9155f02c60ce","employeeId":"6b2d3c11-0a8d-4a91-8d71-06d4b59b1e9f"}
```

```json
{"id":"71183a5c-70ca-454b-901a-3fdaf9bd66e7","shiftId":"475c05de-8c07-4af8-beb7-9155f02c60ce","employeeId":"6b2d3c11-0a8d-4a91-8d71-06d4b59b1e9f"}
```

`PATCH /assignments/71183a5c-70ca-454b-901a-3fdaf9bd66e7` with `{"employeeId":"ac370add-8e1b-405a-972b-ff4d64b75601"}` replaces the employee and returns `200` with the updated `Assignment`; a rule failure leaves the prior assignment intact.

Every create or replacement rechecks all hard constraints atomically. A recommendation does not reserve a shift place or employee capacity.

## Reports

All report endpoints require `weekStart=YYYY-MM-DD`, which must be an ISO Monday in the configured business time zone. Responses include the effective IANA `timeZone`.

| Method and path | Success and meaning |
| --- | --- |
| `GET /reports/weekly-schedule?weekStart=2026-12-14` | `200` `WeeklyScheduleResponse`; all week's shifts and confirmed assignments |
| `GET /reports/weekly-hours?weekStart=2026-12-14` | `200` `WeeklyHoursResponse`; all confirmed minutes per active employee (including zero) and per inactive employee with ended work that week |
| `GET /reports/unfilled-shifts?weekStart=2026-12-14` | `200` `UnfilledShiftsResponse`; only shifts with unfilled places |

Representative weekly-hours response:

```json
{"weekStart":"2026-12-14","timeZone":"UTC","employees":[{"employeeId":"6b2d3c11-0a8d-4a91-8d71-06d4b59b1e9f","assignedMinutes":480}]}
```

Representative weekly-schedule and unfilled-shift responses:

```json
{"weekStart":"2026-12-14","timeZone":"UTC","shifts":[{"shift":{"id":"475c05de-8c07-4af8-beb7-9155f02c60ce","requiredRoleId":"barista","startsAt":"2026-12-14T09:00:00Z","endsAt":"2026-12-14T13:00:00Z","requiredHeadcount":2},"assignments":[{"id":"71183a5c-70ca-454b-901a-3fdaf9bd66e7","shiftId":"475c05de-8c07-4af8-beb7-9155f02c60ce","employeeId":"6b2d3c11-0a8d-4a91-8d71-06d4b59b1e9f"}]}]}
```

```json
{"weekStart":"2026-12-14","timeZone":"UTC","shifts":[{"shiftId":"475c05de-8c07-4af8-beb7-9155f02c60ce","requiredRoleId":"barista","startsAt":"2026-12-14T09:00:00Z","endsAt":"2026-12-14T13:00:00Z","unfilledHeadcount":1}]}
```

Unfilled headcount is `requiredHeadcount - confirmed assignment count`, never less than zero. Durations are reported in whole minutes.

## Error example

```json
{"code":"SCHEDULING_CONFLICT","message":"The employee is already assigned to an overlapping shift.","details":[{"field":"employeeId","message":"Conflicts with assignment 71183a5c-70ca-454b-901a-3fdaf9bd66e7."}],"requestId":"req-4c70"}
```

See `BUSINESS_RULES.md` for exact validation semantics and stable candidate ordering.
