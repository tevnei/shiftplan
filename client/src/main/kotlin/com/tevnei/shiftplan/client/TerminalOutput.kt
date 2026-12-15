package com.tevnei.shiftplan.client

import com.tevnei.shiftplan.shared.Assignment
import com.tevnei.shiftplan.shared.Availability
import com.tevnei.shiftplan.shared.Employee
import com.tevnei.shiftplan.shared.RecommendationResponse
import com.tevnei.shiftplan.shared.Shift
import com.tevnei.shiftplan.shared.UnfilledShiftsResponse
import com.tevnei.shiftplan.shared.WeeklyHoursResponse
import com.tevnei.shiftplan.shared.WeeklyScheduleResponse

internal fun Operation.employeeTable(values: List<Employee>) = grid(
    "Employees (${values.size})",
    listOf("Name", "Status", "Roles", "Weekly cap", "Employee ID"),
    values.map {
        listOf(
            it.displayName.clean(), if (it.active) "Active" else "Inactive",
            it.roleIds.sorted().joinToString(", ").clean().ifEmpty { "-" },
            duration(it.maxWeeklyMinutes.toLong()), it.id.value.clean(),
        )
    },
)

internal fun Operation.candidateTable(value: RecommendationResponse): String {
    if (value.candidates.isEmpty()) return "No eligible employees for shift ${value.shiftId.value.clean()}."
    return grid(
        "Candidates for shift ${value.shiftId.value.clean()} (not yet assigned)",
        listOf("Rank", "Employee ID", "Week so far"),
        value.candidates.map {
            listOf(it.rank.toString(), it.employeeId.value.clean(), duration(it.assignedMinutesInWeek.toLong()))
        },
    )
}

internal fun Operation.scheduleTable(value: WeeklyScheduleResponse) = grid(
    "Weekly schedule | ${value.weekStart.clean()} (${value.timeZone.clean()}) | Shifts: ${value.shifts.size}",
    listOf("Start / end UTC", "Role", "Filled", "Shift ID / assigned employees"),
    value.shifts.map { item ->
        val shift = item.shift
        val ids = item.assignments.joinToString("\n") { it.employeeId.value.clean() }
        listOf(
            interval(shift.startsAt, shift.endsAt), shift.requiredRoleId.clean(),
            "${item.assignments.size}/${shift.requiredHeadcount}", "${shift.id.value.clean()}\n${ids.ifEmpty { "-" }}",
        )
    },
)

internal fun Operation.hoursTable(value: WeeklyHoursResponse): String {
    val total = value.employees.sumOf { it.assignedMinutes.toLong() }
    return grid(
        "Weekly hours | ${value.weekStart.clean()} (${value.timeZone.clean()}) | Total ${duration(total)}",
        listOf("Employee ID", "Hours", "Minutes"),
        value.employees.map {
            listOf(it.employeeId.value.clean(), duration(it.assignedMinutes.toLong()), it.assignedMinutes.toString())
        },
    )
}

internal fun Operation.unfilledTable(value: UnfilledShiftsResponse): String {
    val total = value.shifts.sumOf { it.unfilledHeadcount.toLong() }
    return grid(
        "Unfilled shifts | ${value.weekStart.clean()} (${value.timeZone.clean()}) | Open places: $total",
        listOf("Open", "Role", "Start / end UTC", "Shift ID"),
        value.shifts.map {
            listOf(
                it.unfilledHeadcount.toString(), it.requiredRoleId.clean(),
                interval(it.startsAt, it.endsAt), it.shiftId.value.clean(),
            )
        },
    )
}

internal fun Operation.shiftTable(values: List<Shift>) = grid(
    "Shifts (${values.size})",
    listOf("Start / end UTC", "Role", "Needed", "Shift ID"),
    values.map {
        listOf(
            interval(it.startsAt, it.endsAt), it.requiredRoleId.clean(),
            it.requiredHeadcount.toString(), it.id.value.clean(),
        )
    },
)

internal fun Operation.availabilityTable(values: List<Availability>) = grid(
    "Availability (${values.size})",
    listOf("Start / end UTC", "Availability ID"),
    values.map { listOf(interval(it.startsAt, it.endsAt), it.id.value.clean()) },
)

internal fun Operation.assignmentTable(values: List<Assignment>) = grid(
    "Confirmed assignments (${values.size})",
    listOf("Assignment ID", "Shift ID / employee ID"),
    values.map { listOf(it.id.value.clean(), "${it.shiftId.value.clean()}\n${it.employeeId.value.clean()}") },
)
