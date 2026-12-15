package com.tevnei.shiftplan.client

import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.parameters.options.required
import com.tevnei.shiftplan.shared.AvailabilityId
import com.tevnei.shiftplan.shared.CreateAvailabilityRequest
import com.tevnei.shiftplan.shared.EmployeeId
import com.tevnei.shiftplan.shared.UpdateAvailabilityRequest

internal fun availabilityCommands() = Group("availability", "Manage employee availability in UTC.").subcommands(
    ListAvailability(),
    CreateAvailability(),
    UpdateAvailability(),
    DeleteAvailability(),
)

private class ListAvailability : Operation("list", "List intervals overlapping the requested range.") {
    private val employee by resourceId("EMPLOYEE_ID")
    private val from by timestamp("--from").required()
    private val to by timestamp("--to").required()

    override suspend fun execute(client: ShiftPlanClient): String =
        show(client.availability.list(EmployeeId(employee), from, to)) {
            availabilityTable(it)
        }
}

private class CreateAvailability : Operation("create", "Add an availability interval.") {
    private val employee by resourceId("EMPLOYEE_ID")
    private val from by timestamp("--from").required()
    private val to by timestamp("--to").required()

    override suspend fun execute(client: ShiftPlanClient): String =
        show(client.availability.create(EmployeeId(employee), CreateAvailabilityRequest(from, to))) {
            "OK  Created availability ${it.id.value.clean()}"
        }
}

private class UpdateAvailability : Operation("update", "Change one or both interval boundaries.") {
    private val employee by resourceId("EMPLOYEE_ID")
    private val id by resourceId("AVAILABILITY_ID")
    private val from by timestamp("--from")
    private val to by timestamp("--to")

    override suspend fun execute(client: ShiftPlanClient): String {
        checkPatch(from, to)
        val request = UpdateAvailabilityRequest(from, to)
        return show(client.availability.update(EmployeeId(employee), AvailabilityId(id), request)) {
            "OK  Updated availability ${it.id.value.clean()}"
        }
    }
}

private class DeleteAvailability : Operation("delete", "Remove an availability interval.") {
    private val employee by resourceId("EMPLOYEE_ID")
    private val id by resourceId("AVAILABILITY_ID")

    override suspend fun execute(client: ShiftPlanClient): String {
        client.availability.delete(EmployeeId(employee), AvailabilityId(id))
        return done("Deleted availability $id.")
    }
}
