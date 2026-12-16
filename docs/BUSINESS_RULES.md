# Scheduling business rules

This document is normative for domain, server, and client work. Unless a later approved issue changes it, all modules must use the same rules.

## Identifiers and roles

- Resource IDs are server-generated UUIDs serialized as strings. Clients must treat IDs as opaque.
- A role ID is a lower-case ASCII slug matching `[a-z0-9]+(?:-[a-z0-9]+)*` (for example, `barista`). Matching is exact; display labels are not used for eligibility.
- An employee is eligible for a shift only when active and their `roleIds` contains the shift's `requiredRoleId`.

## Time and interval semantics

- Transport timestamps use UTC years 0000 through 9999 and are ISO-8601 UTC instants ending in `Z`, for example `2026-12-14T09:00:00Z`. Offset timestamps such as `+08:00` are rejected at the contract boundary. Timestamp precision for availability and shift boundaries is whole minutes; seconds and fractional seconds must be zero.
- Intervals are half-open: `[startsAt, endsAt)`. A valid interval has `startsAt < endsAt`. Two intervals that meet exactly at an endpoint do not overlap; an assignment ending at 12:00 does not conflict with one starting at 12:00.
- Shifts may cross midnight. They may not cross the business week's boundary. A shift's start and end must fall within the same business week, where the end may equal the next Monday boundary only if the shift is treated as ending at that boundary; such a shift is assigned to the preceding week.
- A week is the ISO week `[Monday 00:00, following Monday 00:00)` in the server-configured IANA business time zone. The time zone is a server setting (default `UTC`), not a client-selected scheduling rule. `weekStart` query values are ISO dates (`YYYY-MM-DD`) and must name that week's Monday. Resolve each local day boundary with the zone rules' `atStartOfDay` behavior (the earliest valid instant on that date); duration and overlap calculations use instants.
- Availability entries describe finite periods when an employee is available. An employee is fully available for a shift if the union of their available intervals covers every instant of the shift without a gap. Adjacent availability intervals jointly cover a shift. No availability entry means unavailable.

## Hard assignment constraints

An assignment is accepted only if all conditions hold:

1. Employee and shift exist; the employee is active.
2. Employee has the exact required role.
3. The employee's availability covers the whole shift.
4. The employee has no other confirmed assignment overlapping the shift (half-open overlap test: `a.start < b.end && b.start < a.end`).
5. The employee is not already assigned to the same shift. A shift with headcount greater than one needs distinct employees for its places.
6. Total confirmed assigned minutes for the employee in the shift's business week, including this shift, do not exceed that employee's `maxWeeklyMinutes`. The value is configured per employee and must be greater than zero and no greater than the system ceiling of 2,400 minutes (40 hours). The full duration of each shift counts; breaks are not modelled in v1.
7. The shift does not already have `requiredHeadcount` confirmed assignments.

Recommendations include only employees satisfying every hard constraint at recommendation time. Creating or changing an assignment rechecks all constraints atomically; a recommendation is advisory and does not reserve capacity.

## Recommendation ordering

Eligible candidates are sorted by:

1. Ascending confirmed assigned minutes in the target shift's business week.
2. Ascending employee UUID string using ordinal, case-sensitive comparison.

Ranks are one-based and contiguous after filtering. The `limit` is applied after sorting. This gives deterministic ordering for equal workloads across all implementations. Recommendation generation does not assign employees or alter stored data.

## Lifecycle decisions

- Creating an assignment confirms it immediately. V1 has no persisted proposal state.
- Cancelling an assignment deletes that assignment. Cancelling a shift is represented by deleting the shift; deletion is rejected while assignments reference it.
- Replacing an assignment changes its employee in one atomic operation and validates the replacement against the same hard constraints. Failed replacements leave the original assignment unchanged.
- Updating an employee, availability interval, or shift must not invalidate a future confirmed assignment. Reducing a shift's headcount below its current confirmed assignment count is also invalid. The server rejects such a change with `SCHEDULING_CONFLICT`; it does not silently rewrite assignments. When replacing an assignment, exclude the assignment being replaced from the employee's workload and overlap calculations before validating the replacement.
- Employee deletion is rejected while assignments reference the employee. Set `active` to `false` to prevent future assignments while preserving history.
- Deactivating an employee prevents new assignments but does not cancel existing assignments. Availability and shift edits are checked against assignments whose shifts have not ended; historical assignments remain reportable.

- Once a shift has a confirmation and its end is at or before server time, the shift and its assignments are read-only. The first confirmation on an ended shift remains possible for backfill after normal validation. It immediately locks all places, even if still under capacity. There is no correction or audit workflow.
- A confirmed shift cannot be moved into the past. For an ongoing or future shift, changing the start, end or required role requires every assignee to be active. Deactivation and headcount-only edits may preserve existing places subject to all other checks.
- Weekly hours include every active employee and inactive employees with at least one ended assignment in that week. Each included row sums all confirmed minutes for the week. The schedule retains all assignments regardless of employee status.

## Explicit v1 limitations

Recurring availability, unpaid breaks, split shifts, overnight shifts spanning the business week, employee-specific overtime policies, multiple stores/time zones in one deployment, role hierarchies, and automatic global optimization are out of scope. A later issue must define these before implementation.

## Design decisions and rationale

- **Role IDs are validated slugs, not a closed enum.** Small businesses can define their own positions without requiring a shared-library release for every new role; exact canonical matching still keeps eligibility deterministic.
- **Availability is represented as explicit one-off UTC intervals.** This avoids introducing recurrence expansion and daylight-saving ambiguity into the first scheduling contract. Recurrence needs separate rules for exceptions and local wall-clock times.
- **Each employee has an explicit weekly limit, capped at 2,400 minutes.** This supports different agreed working limits while enforcing one system ceiling. The cap prevents an employee configuration from disabling the hard safety bound.
- **Timestamps use UTC instants; reports use a configured business zone.** Instants make overlap and elapsed-duration calculations unambiguous. A server-owned IANA zone gives all clients identical week boundaries and prevents callers from changing eligibility by selecting a time zone.
- **Shifts may cross midnight but not a business-week boundary.** Overnight coverage remains possible while each shift and its full duration belong to exactly one weekly limit/report bucket.
- **Assignments confirm immediately and recommendations do not reserve.** This avoids a proposal lifecycle and stale reservations in v1; the server must revalidate atomically when an assignment is created or replaced.
- **Cancellation deletes an assignment; referenced employees and shifts cannot be hard-deleted.** This keeps the small v1 lifecycle simple while preventing dangling schedule records. Deactivating an employee preserves historical identity.
