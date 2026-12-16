package com.tevnei.shiftplan.domain

import com.tevnei.shiftplan.shared.Assignment
import com.tevnei.shiftplan.shared.Availability
import com.tevnei.shiftplan.shared.Employee
import com.tevnei.shiftplan.shared.RecommendedEmployee
import com.tevnei.shiftplan.shared.Shift
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

enum class SchedulingViolation {
    INVALID_SHIFT_INTERVAL,
    SHIFT_CROSSES_BUSINESS_WEEK,
    EMPLOYEE_INACTIVE,
    ROLE_MISMATCH,
    AVAILABILITY_GAP,
    DUPLICATE_ASSIGNMENT,
    SHIFT_OVERLAP,
    WEEKLY_HOURS_EXCEEDED,
    SHIFT_CAPACITY_REACHED,
    INVALID_EMPLOYEE_WEEKLY_LIMIT,
    INVALID_SHIFT_CAPACITY,
    EMPLOYEE_NOT_FOUND,
    ASSIGNMENT_NOT_FOUND,
}

data class AssignmentValidation(
    val violations: Set<SchedulingViolation>,
) {
    val isValid: Boolean get() = violations.isEmpty()
}

data class WeeklyInterval(
    val startsAt: Instant,
    val endsAt: Instant,
)

data class SchedulingContext(
    val employees: Collection<Employee>,
    val availabilities: Collection<Availability>,
    val shifts: Collection<Shift>,
    val assignments: Collection<Assignment>,
    val businessTimeZone: ZoneId,
)

private data class AssignmentCheckContext(
    val employee: Employee,
    val shift: Shift,
    val requestedInterval: WeeklyInterval,
    val businessWeek: WeeklyInterval,
    val schedulingContext: SchedulingContext,
)

private class BusinessWeekCalculator {
    fun businessWeek(instant: Instant, zone: ZoneId): WeeklyInterval {
        val monday = instant.atZone(zone).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return weekForMonday(monday, zone)
    }

    private fun weekForMonday(monday: LocalDate, zone: ZoneId): WeeklyInterval = WeeklyInterval(
        monday.atStartOfDay(zone).toInstant(),
        monday.plusDays(DAYS_PER_WEEK).atStartOfDay(zone).toInstant(),
    )

    private companion object {
        const val DAYS_PER_WEEK = 7L
    }
}

private class AssignmentValidator(
    private val businessWeekCalculator: BusinessWeekCalculator,
) {
    fun validateAssignment(
        employee: Employee,
        shift: Shift,
        context: SchedulingContext,
        replacingAssignmentId: String? = null,
    ): AssignmentValidation {
        val interval = shiftInterval(shift)
            ?: return AssignmentValidation(setOf(SchedulingViolation.INVALID_SHIFT_INTERVAL))
        val existing = context.assignments.filterNot { it.id.value == replacingAssignmentId }
        val week = businessWeekCalculator.businessWeek(interval.startsAt, context.businessTimeZone)
        val validationContext = context.copy(
            shifts = context.shifts + shift,
            assignments = existing,
        )
        val checkContext = AssignmentCheckContext(
            employee,
            shift,
            interval,
            week,
            validationContext,
        )
        val violations = linkedSetOf<SchedulingViolation>()

        validateShiftPolicy(employee, shift, interval, week, violations)
        validateEmployee(employee, shift, violations)
        if (!isFullyAvailable(employee.id.value, shift, context.availabilities)) {
            violations += SchedulingViolation.AVAILABILITY_GAP
        }
        validateAssignmentConflicts(checkContext, violations)
        validateWeeklyLimit(checkContext, violations)
        validateShiftCapacity(shift, validationContext.assignments, violations)
        if (context.employees.none { it.id == employee.id }) violations += SchedulingViolation.EMPLOYEE_NOT_FOUND
        return AssignmentValidation(violations)
    }

    private fun validateShiftPolicy(
        employee: Employee,
        shift: Shift,
        interval: WeeklyInterval,
        week: WeeklyInterval,
        violations: MutableSet<SchedulingViolation>,
    ) {
        if (interval.endsAt > week.endsAt) violations += SchedulingViolation.SHIFT_CROSSES_BUSINESS_WEEK
        if (shift.requiredHeadcount <= 0) violations += SchedulingViolation.INVALID_SHIFT_CAPACITY
        if (employee.maxWeeklyMinutes <= 0 || employee.maxWeeklyMinutes > MAX_WEEKLY_MINUTES) {
            violations += SchedulingViolation.INVALID_EMPLOYEE_WEEKLY_LIMIT
        }
    }

    private fun validateEmployee(
        employee: Employee,
        shift: Shift,
        violations: MutableSet<SchedulingViolation>,
    ) {
        if (!employee.active) violations += SchedulingViolation.EMPLOYEE_INACTIVE
        if (shift.requiredRoleId !in employee.roleIds) violations += SchedulingViolation.ROLE_MISMATCH
    }

    private fun validateAssignmentConflicts(
        context: AssignmentCheckContext,
        violations: MutableSet<SchedulingViolation>,
    ) {
        val assignments = context.schedulingContext.assignments
        if (assignments.any {
                it.employeeId == context.employee.id && it.shiftId == context.shift.id
            }
        ) {
            violations += SchedulingViolation.DUPLICATE_ASSIGNMENT
        }
        val shiftsById = context.schedulingContext.shifts.associateBy { it.id }
        val overlapsExisting = assignments.asSequence()
            .filter { it.employeeId == context.employee.id }
            .mapNotNull { shiftsById[it.shiftId] }
            .mapNotNull(::shiftInterval)
            .any { overlaps(context.requestedInterval, it) }
        if (overlapsExisting) violations += SchedulingViolation.SHIFT_OVERLAP
    }

    private fun validateWeeklyLimit(
        context: AssignmentCheckContext,
        violations: MutableSet<SchedulingViolation>,
    ) {
        val shiftsById = context.schedulingContext.shifts.associateBy { it.id }
        val assignedMinutes = context.schedulingContext.assignments.asSequence()
            .filter { it.employeeId == context.employee.id }
            .mapNotNull { shiftsById[it.shiftId] }
            .filter { it.startsAt.value in context.businessWeek.startsAt..<context.businessWeek.endsAt }
            .sumOf { Duration.between(it.startsAt.value, it.endsAt.value).toMinutes() }
        val requestedMinutes = Duration.between(
            context.requestedInterval.startsAt,
            context.requestedInterval.endsAt,
        ).toMinutes()
        if (assignedMinutes + requestedMinutes > context.employee.maxWeeklyMinutes.toLong()) {
            violations += SchedulingViolation.WEEKLY_HOURS_EXCEEDED
        }
    }

    private fun validateShiftCapacity(
        shift: Shift,
        assignments: Collection<Assignment>,
        violations: MutableSet<SchedulingViolation>,
    ) {
        val assignedToShift = assignments.count { it.shiftId == shift.id }
        if (assignedToShift >= shift.requiredHeadcount) violations += SchedulingViolation.SHIFT_CAPACITY_REACHED
    }

    private fun shiftInterval(shift: Shift): WeeklyInterval? {
        val start = shift.startsAt.value
        val end = shift.endsAt.value
        if (!start.isBefore(end)) return null
        return WeeklyInterval(start, end)
    }

    private fun isFullyAvailable(
        employeeId: String,
        shift: Shift,
        availabilities: Collection<Availability>,
    ): Boolean {
        val intervals = availabilities.asSequence()
            .filter { it.employeeId.value == employeeId && it.startsAt.value < it.endsAt.value }
            .map { WeeklyInterval(it.startsAt.value, it.endsAt.value) }
            .filter { it.startsAt < shift.endsAt.value && it.endsAt > shift.startsAt.value }
            .sortedBy { it.startsAt }
            .toList()
        var coveredUntil = shift.startsAt.value
        for (interval in intervals) {
            if (interval.startsAt > coveredUntil) break
            if (interval.endsAt > coveredUntil) coveredUntil = interval.endsAt
            if (coveredUntil >= shift.endsAt.value) return true
        }
        return false
    }

    private fun overlaps(first: WeeklyInterval, second: WeeklyInterval): Boolean =
        first.startsAt < second.endsAt && second.startsAt < first.endsAt

    private companion object {
        const val MAX_WEEKLY_MINUTES = 2_400
    }
}

/** Pure scheduling policy; persistence and transaction boundaries belong to the server. */
class SchedulingEngine {
    private val businessWeekCalculator = BusinessWeekCalculator()
    private val assignmentValidator = AssignmentValidator(businessWeekCalculator)

    fun validateAssignment(
        employee: Employee,
        shift: Shift,
        context: SchedulingContext,
        replacingAssignmentId: String? = null,
    ): AssignmentValidation =
        assignmentValidator.validateAssignment(employee, shift, context, replacingAssignmentId)

    fun recommend(
        shift: Shift,
        context: SchedulingContext,
        limit: Int,
    ): List<RecommendedEmployee> {
        require(limit in 1..MAX_RECOMMENDATION_LIMIT) { "limit must be between 1 and $MAX_RECOMMENDATION_LIMIT" }
        // Capacity is global. All other eligibility and ranking inputs are per employee.
        if (context.assignments.count { it.shiftId == shift.id } >= shift.requiredHeadcount) return emptyList()
        val assignments = context.assignments.groupBy { it.employeeId }
        val availability = context.availabilities.groupBy { it.employeeId }
        val shifts = context.shifts.associateBy { it.id }
        return context.employees.asSequence()
            .mapNotNull { candidate ->
                val jobs = assignments[candidate.id].orEmpty()
                val personal = context.copy(
                    employees = listOf(candidate),
                    assignments = jobs,
                    availabilities = availability[candidate.id].orEmpty(),
                    shifts = jobs.mapNotNull { shifts[it.shiftId] },
                )
                if (!validateAssignment(candidate, shift, personal).isValid) return@mapNotNull null
                candidate to assignedMinutesInWeek(candidate.id.value, shift, personal)
            }
            .sortedWith(compareBy<Pair<Employee, Long>> { it.second }.thenBy { it.first.id.value })
            .take(limit)
            .mapIndexed { index, (employee, minutes) ->
                RecommendedEmployee(employee.id, minutes.toInt(), index + FIRST_RANK)
            }
            .toList()
    }

    fun validateCancellation(assignmentId: String, context: SchedulingContext): AssignmentValidation =
        if (context.assignments.any { it.id.value == assignmentId }) {
            AssignmentValidation(emptySet())
        } else {
            AssignmentValidation(setOf(SchedulingViolation.ASSIGNMENT_NOT_FOUND))
        }

    fun validateReplacement(
        assignmentId: String,
        replacement: Employee,
        shift: Shift,
        context: SchedulingContext,
    ): AssignmentValidation {
        if (context.assignments.none { it.id.value == assignmentId && it.shiftId == shift.id }) {
            return AssignmentValidation(setOf(SchedulingViolation.ASSIGNMENT_NOT_FOUND))
        }
        return validateAssignment(replacement, shift, context, replacingAssignmentId = assignmentId)
    }

    fun businessWeek(instant: Instant, zone: ZoneId): WeeklyInterval =
        businessWeekCalculator.businessWeek(instant, zone)

    private fun assignedMinutesInWeek(
        employeeId: String,
        targetShift: Shift,
        context: SchedulingContext,
    ): Long {
        val week = businessWeek(targetShift.startsAt.value, context.businessTimeZone)
        val shiftsById = context.shifts.associateBy { it.id }
        return context.assignments.asSequence()
            .filter { it.employeeId.value == employeeId }
            .mapNotNull { shiftsById[it.shiftId] }
            .filter { it.startsAt.value in week.startsAt..<week.endsAt }
            .sumOf { Duration.between(it.startsAt.value, it.endsAt.value).toMinutes() }
    }

    private companion object {
        const val FIRST_RANK = 1
        const val MAX_RECOMMENDATION_LIMIT = 100
    }
}
