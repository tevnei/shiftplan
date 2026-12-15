package com.tevnei.shiftplan.client

import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.restrictTo
import com.tevnei.shiftplan.shared.AssignmentId
import com.tevnei.shiftplan.shared.CreateAssignmentRequest
import com.tevnei.shiftplan.shared.DEFAULT_RECOMMENDATION_LIMIT
import com.tevnei.shiftplan.shared.EmployeeId
import com.tevnei.shiftplan.shared.RecommendationRequest
import com.tevnei.shiftplan.shared.ReplaceAssignmentRequest
import com.tevnei.shiftplan.shared.ShiftId

internal fun scheduleCommands() = Group("schedule", "Recommend staff and manage confirmed assignments.").subcommands(
    ListSchedule(),
    RecommendSchedule(),
    ConfirmSchedule(),
    CancelSchedule(),
    ReplaceSchedule(),
)

private class ListSchedule : Operation("list", "List confirmed assignments for a week.") {
    private val start by week()
    private val employee by option("--employee", help = "Filter by employee ID.")

    override suspend fun execute(client: ShiftPlanClient): String =
        show(client.scheduling.assignments(start, employee?.let(::EmployeeId))) {
            assignmentTable(it)
        }
}

private const val MAX_CANDIDATES = 100

private class RecommendSchedule : Operation("recommend", "Rank eligible employees without reserving a place.") {
    private val shift by resourceId("SHIFT_ID")
    private val limit by option("--limit", help = "Maximum candidates (1-100, default 5).")
        .int().restrictTo(1, MAX_CANDIDATES)

    override suspend fun execute(client: ShiftPlanClient): String {
        val request = RecommendationRequest(ShiftId(shift), limit ?: DEFAULT_RECOMMENDATION_LIMIT)
        return show(client.scheduling.recommend(request)) {
            candidateTable(it)
        }
    }
}

private class ConfirmSchedule : Operation("confirm", "Assign an employee to a shift.") {
    private val shift by resourceId("SHIFT_ID")
    private val employee by resourceId("EMPLOYEE_ID")

    override suspend fun execute(client: ShiftPlanClient): String =
        show(client.scheduling.confirm(CreateAssignmentRequest(ShiftId(shift), EmployeeId(employee)))) {
            "OK  Confirmed assignment ${it.id.value.clean()}"
        }
}

private class CancelSchedule : Operation("cancel", "Cancel a confirmed assignment.") {
    private val id by resourceId("ASSIGNMENT_ID")

    override suspend fun execute(client: ShiftPlanClient): String {
        client.scheduling.cancel(AssignmentId(id))
        return done("Cancelled assignment $id.")
    }
}

private class ReplaceSchedule : Operation("replace", "Replace the assigned employee.") {
    private val id by resourceId("ASSIGNMENT_ID")
    private val employee by resourceId("NEW_EMPLOYEE_ID")

    override suspend fun execute(client: ShiftPlanClient): String {
        val request = ReplaceAssignmentRequest(EmployeeId(employee))
        return show(client.scheduling.replace(AssignmentId(id), request)) {
            "OK  Replaced employee on assignment ${it.id.value.clean()}"
        }
    }
}
