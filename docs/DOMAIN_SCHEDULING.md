# Domain scheduling engine

`domain` exposes a pure `SchedulingEngine` over `shared` models. The engine delegates assignment checks to an internal validator and local week-boundary calculations to an internal calculator. It does not read or write storage and has no transport or persistence dependencies. A server handler loads the current employee, shift, availability, shift catalog, and confirmed assignments, then passes that snapshot to the engine.

## Main calls

```kotlin
val engine = SchedulingEngine()
val context = SchedulingContext(
    employees = employees,
    availabilities = availability,
    shifts = shifts,
    assignments = assignments,
    businessTimeZone = ZoneId.of("Europe/Dublin"),
)
val result = engine.validateAssignment(
    employee = employee,
    shift = shift,
    context = context,
)
if (!result.isValid) {
    // Map result.violations to the API's SCHEDULING_CONFLICT details.
}
```

Treat `SchedulingContext` as a read-only snapshot of the relevant collections and business time zone; the engine does not mutate it. Construct a fresh context from current persisted state for each operation. `recommend(shift, context, limit)` returns shared `RecommendedEmployee` DTOs with one-based ranks. It filters every hard constraint, then orders by assigned minutes in the shift's business week and employee ID. The requested limit is restricted to 1–100.

`validateCancellation(assignmentId, context)` reports whether the assignment exists. `validateReplacement(assignmentId, replacement, shift, context)` first verifies that the assignment belongs to the supplied shift, then excludes that assignment while validating the replacement employee. Both return validation results only; neither mutates the context or performs a transaction. The server must persist a successful replacement atomically and handle concurrent updates by reloading/revalidating inside its transaction.

## Violation mapping

`SchedulingViolation` is transport-neutral. Rule conflicts such as inactive employee, role mismatch, incomplete availability, duplicate assignment, overlap, weekly limit, cross-week shift, invalid capacity, and full shift map to API `SCHEDULING_CONFLICT`. Invalid employee policy values should be rejected when employee input is validated by the server. `EMPLOYEE_NOT_FOUND` and `ASSIGNMENT_NOT_FOUND` map to resource-not-found behavior. The domain module deliberately does not construct Ktor responses or shared HTTP error DTOs.

## Time and workload calculation

The server supplies the configured IANA `ZoneId`. Business week boundaries are local Mondays converted with `LocalDate.atStartOfDay(zone)`, so daylight-saving weeks may contain 167 or 169 elapsed hours. A shift is attributed to the week containing its start; its end may equal that week's exclusive boundary, but may not extend beyond it. Confirmed assignment minutes sum full shift durations for shifts whose start belongs to that week. The employee-specific `maxWeeklyMinutes` is checked against the 2,400-minute system ceiling.

Availability coverage merges adjacent or overlapping intervals conceptually and requires gap-free coverage of the complete half-open shift interval. Shift conflicts use the same half-open overlap predicate as `BUSINESS_RULES.md`. A shift ending exactly at the exclusive week boundary is valid; a shift extending beyond it is rejected. Phase 3A supplies no locking: callers must revalidate inside persistence transactions when writing.
