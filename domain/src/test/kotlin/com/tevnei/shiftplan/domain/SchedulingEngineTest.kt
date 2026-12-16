package com.tevnei.shiftplan.domain

import com.tevnei.shiftplan.shared.Assignment
import com.tevnei.shiftplan.shared.AssignmentId
import com.tevnei.shiftplan.shared.Availability
import com.tevnei.shiftplan.shared.AvailabilityId
import com.tevnei.shiftplan.shared.Employee
import com.tevnei.shiftplan.shared.EmployeeId
import com.tevnei.shiftplan.shared.Shift
import com.tevnei.shiftplan.shared.ShiftId
import com.tevnei.shiftplan.shared.UtcInstant
import java.time.Duration
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SchedulingEngineTest {
    private val engine = SchedulingEngine()
    private val utc = ZoneId.of("UTC")

    @Test
    fun `adjacent availability windows fully cover a shift`() {
        val employee = employee("emp-a")
        val shift = shift("shift-a", "2026-12-14T09:00:00Z", "2026-12-14T13:00:00Z")
        val availability = listOf(
            availability("emp-a", "2026-12-14T09:00:00Z", "2026-12-14T11:00:00Z"),
            availability("emp-a", "2026-12-14T11:00:00Z", "2026-12-14T13:00:00Z"),
        )

        val result = validate(employee, shift, context(listOf(employee), availability))

        assertTrue(result.isValid)
    }

    @Test
    fun `role mismatch and availability gap reject assignment`() {
        val employee = employee("emp-a", roles = setOf("cashier"))
        val shift = shift("shift-a", "2026-12-14T09:00:00Z", "2026-12-14T13:00:00Z")
        val availability = listOf(availability("emp-a", "2026-12-14T09:00:00Z", "2026-12-14T11:00:00Z"))

        val result = validate(employee, shift, context(listOf(employee), availability))

        assertEquals(
            setOf(SchedulingViolation.ROLE_MISMATCH, SchedulingViolation.AVAILABILITY_GAP),
            result.violations,
        )
    }

    @Test
    fun `overlap is half open and duplicate assignment is separately reported`() {
        val employee = employee("emp-a")
        val target = shift("shift-b", "2026-12-14T12:00:00Z", "2026-12-14T14:00:00Z")
        val adjacent = shift("shift-a", "2026-12-14T10:00:00Z", "2026-12-14T12:00:00Z")
        val priorAssignment = assignment("assign-a", "emp-a", "shift-a")
        val fullAvailability = listOf(availability("emp-a", "2026-12-14T09:00:00Z", "2026-12-14T18:00:00Z"))
        assertTrue(validate(employee, target, context(
            listOf(employee), fullAvailability, listOf(adjacent), listOf(priorAssignment),
        )).isValid)

        val overlapping = adjacent.copy(endsAt = time("2026-12-14T12:01:00Z"))
        val overlapResult = validate(employee, target, context(
            listOf(employee),
            listOf(availability("emp-a", "2026-12-14T09:00:00Z", "2026-12-14T18:00:00Z")),
            listOf(overlapping),
            listOf(priorAssignment),
        ))
        assertTrue(SchedulingViolation.SHIFT_OVERLAP in overlapResult.violations)

        val duplicateResult = validate(employee, adjacent, context(
            listOf(employee),
            listOf(availability("emp-a", "2026-12-14T09:00:00Z", "2026-12-14T18:00:00Z")),
            listOf(adjacent),
            listOf(priorAssignment),
        ))
        assertTrue(SchedulingViolation.DUPLICATE_ASSIGNMENT in duplicateResult.violations)
    }

    @Test
    fun `employee-specific weekly limit is enforced while system ceiling is validated`() {
        val employee = employee("emp-a", maxWeeklyMinutes = 240)
        val earlier = shift("shift-a", "2026-12-14T09:00:00Z", "2026-12-14T11:00:00Z")
        val requested = shift("shift-b", "2026-12-14T12:00:00Z", "2026-12-14T14:00:00Z")
        val previousAssignment = assignment("assign-a", "emp-a", "shift-a")
        val available = listOf(availability("emp-a", "2026-12-14T09:00:00Z", "2026-12-14T15:00:00Z"))

        assertTrue(validate(employee, requested, context(
            listOf(employee), available, listOf(earlier), listOf(previousAssignment),
        )).isValid)
        val lowerLimit = employee.copy(maxWeeklyMinutes = 239)
        assertTrue(SchedulingViolation.WEEKLY_HOURS_EXCEEDED in validate(lowerLimit, requested, context(
            listOf(lowerLimit), available, listOf(earlier), listOf(previousAssignment),
        )).violations)
        val invalidLimit = employee.copy(maxWeeklyMinutes = 2_401)
        assertTrue(SchedulingViolation.INVALID_EMPLOYEE_WEEKLY_LIMIT in validate(
            invalidLimit, requested, context(listOf(invalidLimit), available),
        ).violations)
    }

    @Test
    fun `workload resets at business week boundary in configured zone`() {
        val employee = employee("emp-a", maxWeeklyMinutes = 240)
        val lastWeekShift = shift("shift-a", "2026-12-13T20:00:00Z", "2026-12-13T22:00:00Z")
        val thisWeekShift = shift("shift-b", "2026-12-14T00:00:00Z", "2026-12-14T02:00:00Z")
        val existing = assignment("assign-a", "emp-a", "shift-a")
        val available = listOf(availability("emp-a", "2026-12-13T19:00:00Z", "2026-12-14T03:00:00Z"))

        assertTrue(validate(employee, thisWeekShift, context(
            listOf(employee), available, listOf(lastWeekShift), listOf(existing),
        )).isValid)
        val week = engine.businessWeek(time("2026-03-08T03:30:00Z").value, ZoneId.of("America/New_York"))
        assertEquals(Duration.ofHours(167), Duration.between(week.startsAt, week.endsAt))

        val autumnWeek = engine.businessWeek(
            time("2026-11-01T05:30:00Z").value,
            ZoneId.of("America/New_York"),
        )
        assertEquals(Duration.ofHours(169), Duration.between(autumnWeek.startsAt, autumnWeek.endsAt))
    }

    @Test
    fun `shift ending exactly at local business week boundary is accepted`() {
        val zone = ZoneId.of("America/New_York")
        val employee = employee("emp-a")
        val boundaryShift = shift("shift-a", "2026-03-09T03:00:00Z", "2026-03-09T04:00:00Z")
        val available = listOf(availability("emp-a", "2026-03-09T02:00:00Z", "2026-03-09T04:00:00Z"))

        val result = validate(employee, boundaryShift, context(listOf(employee), available, zone = zone))

        assertTrue(result.isValid)
    }

    @Test
    fun `cross-week shift and capacity are rejected`() {
        val zone = ZoneId.of("America/New_York")
        val employee = employee("emp-a")
        val crossing = shift("shift-a", "2026-03-09T03:00:00Z", "2026-03-09T04:30:00Z")
        val crossingAvailability = listOf(availability("emp-a", "2026-03-09T02:00:00Z", "2026-03-09T05:00:00Z"))
        val crossingResult = validate(employee, crossing, context(listOf(employee), crossingAvailability, zone = zone))
        assertTrue(SchedulingViolation.SHIFT_CROSSES_BUSINESS_WEEK in crossingResult.violations)

        val fullShift = shift("shift-full", "2026-12-14T09:00:00Z", "2026-12-14T10:00:00Z", headcount = 1)
        val fullAssignment = assignment("assign-a", "emp-a", "shift-full")
        val capacityResult = validate(employee, fullShift, context(
            listOf(employee),
            listOf(availability("emp-a", "2026-12-14T09:00:00Z", "2026-12-14T10:00:00Z")),
            listOf(fullShift),
            listOf(fullAssignment),
        ))
        assertTrue(SchedulingViolation.SHIFT_CAPACITY_REACHED in capacityResult.violations)
    }

    @Test
    fun `recommendations sort by current weekly workload then employee id`() {
        val lowIdTie = employee("emp-a")
        val highIdTie = employee("emp-b")
        val heavier = employee("emp-c")
        val target = shift("shift-target", "2026-12-14T16:00:00Z", "2026-12-14T17:00:00Z")
        val existingShift = shift("shift-existing", "2026-12-14T09:00:00Z", "2026-12-14T10:00:00Z")
        val candidates = listOf(lowIdTie, highIdTie, heavier)
        val availability = candidates.map { availability(it.id.value, "2026-12-14T08:00:00Z", "2026-12-14T18:00:00Z") }
        val assignments = listOf(assignment("assign-c", "emp-c", "shift-existing"))

        val result = engine.recommend(
            target,
            context(candidates, availability, listOf(existingShift), assignments),
            limit = 3,
        )

        assertEquals(listOf("emp-a", "emp-b", "emp-c"), result.map { it.employeeId.value })
        assertEquals(listOf(0, 0, 60), result.map { it.assignedMinutesInWeek })
        assertEquals(listOf(1, 2, 3), result.map { it.rank })
    }

    @Test
    fun `replacement validation excludes original assignment and failure does not mutate inputs`() {
        val current = employee("emp-a", maxWeeklyMinutes = 120)
        val replacement = employee("emp-b", maxWeeklyMinutes = 30)
        val target = shift("shift-a", "2026-12-14T09:00:00Z", "2026-12-14T10:00:00Z")
        val original = assignment("assign-a", "emp-a", "shift-a")
        val originalState = listOf(original)
        val availability = listOf(availability("emp-b", "2026-12-14T09:00:00Z", "2026-12-14T10:00:00Z"))

        val result = engine.validateReplacement(
            original.id.value,
            replacement,
            target,
            context(listOf(current, replacement), availability, listOf(target), originalState),
        )

        assertFalse(result.isValid)
        assertTrue(SchedulingViolation.WEEKLY_HOURS_EXCEEDED in result.violations)
        assertEquals(listOf(original), originalState)
        val cancellationContext = context(listOf(current), emptyList(), listOf(target), originalState)
        assertTrue(engine.validateCancellation(original.id.value, cancellationContext).isValid)
        assertFalse(engine.validateCancellation("missing", cancellationContext).isValid)
        val missingAssignment = engine.validateReplacement(
            "missing",
            replacement,
            target,
            context(listOf(current, replacement), availability, listOf(target), originalState),
        )
        assertEquals(setOf(SchedulingViolation.ASSIGNMENT_NOT_FOUND), missingAssignment.violations)
        val otherShift = shift("shift-other", "2026-12-14T11:00:00Z", "2026-12-14T12:00:00Z")
        val wrongShift = engine.validateReplacement(
            original.id.value,
            replacement,
            otherShift,
            context(listOf(current, replacement), availability, listOf(target, otherShift), originalState),
        )
        assertEquals(setOf(SchedulingViolation.ASSIGNMENT_NOT_FOUND), wrongShift.violations)
    }

    @Test
    fun `replacement validation accepts an eligible employee without mutating inputs`() {
        val current = employee("emp-a")
        val replacement = employee("emp-b")
        val target = shift("shift-a", "2026-12-14T09:00:00Z", "2026-12-14T10:00:00Z")
        val original = assignment("assign-a", "emp-a", "shift-a")
        val originalState = listOf(original)
        val available = listOf(availability("emp-b", "2026-12-14T09:00:00Z", "2026-12-14T10:00:00Z"))

        val result = engine.validateReplacement(
            original.id.value,
            replacement,
            target,
            context(listOf(current, replacement), available, listOf(target), originalState),
        )

        assertTrue(result.isValid)
        assertEquals(listOf(original), originalState)
    }

    @Test
    fun `recommendation preserves global capacity and matches individual validation across weeks`() {
        val staff = listOf(employee("a"), employee("b"), employee("c"), employee("d"))
        val target = shift("target", "2026-12-14T09:00:00Z", "2026-12-14T10:00:00Z", 2)
        val prior = shift("prior", "2026-12-13T23:00:00Z", "2026-12-14T00:00:00Z")
        val earlier = shift("earlier", "2026-12-14T08:00:00Z", "2026-12-14T09:00:00Z")
        val jobs = listOf(assignment("1", "a", "target"), assignment("2", "b", "earlier"),
            assignment("3", "c", "prior"), assignment("4", "d", "overlap"))
        val windows = staff.map { availability(it.id.value, prior.startsAt.toString(), target.endsAt.toString()) }
        val overlap = target.copy(id = ShiftId("overlap"))
        val state = context(staff, windows, listOf(prior, earlier, target, overlap), jobs)
        val results = engine.recommend(target, state, staff.size)
        assertEquals(staff.filter { validate(it, target, state).isValid }.map { it.id }.toSet(),
            results.map { it.employeeId }.toSet())
        assertEquals(listOf("c", "b"), results.map { it.employeeId.value })
        assertEquals(listOf(0, 60), results.map { it.assignedMinutesInWeek })
        assertTrue(engine.recommend(target.copy(requiredHeadcount = 1), state, 1).isEmpty())
        for (limit in listOf(0, 101)) {
            assertFailsWith<IllegalArgumentException> { engine.recommend(target, state, limit) }
        }
    }

    @Test
    fun `invalid capacity missing employee and weekly ceilings are independent violations`() {
        val target = shift("s", "2026-12-14T09:00:00Z", "2026-12-14T10:00:00Z", 0)
        val state = context(emptyList(), emptyList())
        for (limit in listOf(0, 2401)) {
            val worker = employee("a", maxWeeklyMinutes = limit)
            val errors = validate(worker, target, state).violations
            assertTrue(SchedulingViolation.EMPLOYEE_NOT_FOUND in errors)
            assertTrue(SchedulingViolation.INVALID_SHIFT_CAPACITY in errors)
            assertTrue(SchedulingViolation.INVALID_EMPLOYEE_WEEKLY_LIMIT in errors)
        }
    }

    @Test
    fun `inactive workers and empty shifts never qualify`() {
        val worker = employee("a").copy(active = false)
        val target = shift("s", "2026-12-14T08:00:00Z", "2026-12-14T09:00:00Z")
        val window = availability("a", target.startsAt.toString(), target.endsAt.toString())
        val state = context(listOf(worker), listOf(window))
        val empty = target.copy(endsAt = target.startsAt)
        assertEquals(setOf(SchedulingViolation.INVALID_SHIFT_INTERVAL), validate(worker, empty, state).violations)
        assertEquals(setOf(SchedulingViolation.EMPLOYEE_INACTIVE), validate(worker, target, state).violations)
        assertTrue(engine.recommend(target, state, 1).isEmpty())
    }

    @Test
    fun `nested and touching windows never shorten or extend coverage spuriously`() {
        val worker = employee("a")
        val target = shift("s", "2026-12-14T08:00:00Z", "2026-12-14T11:00:00Z")
        fun window(from: String, to: String) =
            availability("a", "2026-12-14T${from}:00:00Z", "2026-12-14T${to}:00:00Z")
        val windows = listOf(window("07", "08"), window("08", "10"), window("09", "10"),
            window("11", "12"), window("10", "10"))
        assertEquals(setOf(SchedulingViolation.AVAILABILITY_GAP),
            validate(worker, target, context(listOf(worker), windows)).violations)
        assertTrue(validate(worker, target, context(listOf(worker), windows + window("10", "11"))).isValid)
    }

    private fun validate(
        employee: Employee,
        shift: Shift,
        context: SchedulingContext,
    ) = engine.validateAssignment(employee, shift, context)

    private fun context(
        employees: Collection<Employee>,
        availability: Collection<Availability>,
        shifts: Collection<Shift> = emptyList(),
        assignments: Collection<Assignment> = emptyList(),
        zone: ZoneId = utc,
    ) = SchedulingContext(employees, availability, shifts, assignments, zone)

    private fun employee(
        id: String,
        roles: Set<String> = setOf("barista"),
        maxWeeklyMinutes: Int = 2_400,
    ) = Employee(EmployeeId(id), id, roles, active = true, maxWeeklyMinutes = maxWeeklyMinutes)

    private fun shift(
        id: String,
        start: String,
        end: String,
        headcount: Int = 1,
    ) = Shift(ShiftId(id), "barista", time(start), time(end), headcount)

    private fun availability(employeeId: String, start: String, end: String) =
        Availability(AvailabilityId("availability-$employeeId-$start"), EmployeeId(employeeId), time(start), time(end))

    private fun assignment(id: String, employeeId: String, shiftId: String) =
        Assignment(AssignmentId(id), ShiftId(shiftId), EmployeeId(employeeId))

    private fun time(value: String) = UtcInstant.parse(value)
}
