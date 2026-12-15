package com.tevnei.shiftplan.client

import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.restrictTo
import com.tevnei.shiftplan.shared.CreateShiftRequest
import com.tevnei.shiftplan.shared.ShiftId
import com.tevnei.shiftplan.shared.UpdateShiftRequest

internal fun shiftCommands() = Group("shift", "Manage shifts and staffing requirements.").subcommands(
    ListShift(),
    GetShift(),
    CreateShift(),
    UpdateShift(),
    DeleteShift(),
)

private class ListShift : Operation("list", "List shifts overlapping the requested UTC range.") {
    private val from by timestamp("--from").required()
    private val to by timestamp("--to").required()

    override suspend fun execute(client: ShiftPlanClient): String =
        show(client.shifts.list(from, to)) {
            shiftTable(it)
        }
}

private class GetShift : Operation("get", "Show a shift by ID.") {
    private val shift by resourceId("SHIFT_ID")

    override suspend fun execute(client: ShiftPlanClient): String =
        show(client.shifts.get(ShiftId(shift))) {
            shiftTable(listOf(it))
        }
}

private class CreateShift : Operation("create", "Create a shift. Headcount defaults to one.") {
    private val role by option("--role", help = "Required role ID.").required()
    private val from by timestamp("--from").required()
    private val to by timestamp("--to").required()
    private val count by option("--headcount", help = "Required staff count.")
        .int().restrictTo(min = 1).default(1)

    override suspend fun execute(client: ShiftPlanClient): String =
        show(client.shifts.create(CreateShiftRequest(role, from, to, count))) {
            "OK  Created shift ${it.id.value.clean()}"
        }
}

private class UpdateShift : Operation("update", "Change selected shift fields.") {
    private val shift by resourceId("SHIFT_ID")
    private val role by option("--role", help = "Required role ID.")
    private val from by timestamp("--from")
    private val to by timestamp("--to")
    private val count by option("--headcount", help = "Required staff count.")
        .int().restrictTo(min = 1)

    override suspend fun execute(client: ShiftPlanClient): String {
        checkPatch(role, from, to, count)
        val request = UpdateShiftRequest(role, from, to, count)
        return show(client.shifts.update(ShiftId(shift), request)) {
            "OK  Updated shift ${it.id.value.clean()}"
        }
    }
}

private class DeleteShift : Operation("delete", "Delete a shift without assignments.") {
    private val shift by resourceId("SHIFT_ID")

    override suspend fun execute(client: ShiftPlanClient): String {
        client.shifts.delete(ShiftId(shift))
        return done("Deleted shift $shift.")
    }
}
