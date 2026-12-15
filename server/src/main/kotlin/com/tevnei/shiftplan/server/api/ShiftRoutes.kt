package com.tevnei.shiftplan.server.api

import com.tevnei.shiftplan.server.persistence.Repositories
import com.tevnei.shiftplan.server.scheduling.SchedulingEditGuard
import com.tevnei.shiftplan.shared.CreateShiftRequest
import com.tevnei.shiftplan.shared.Shift
import com.tevnei.shiftplan.shared.ShiftId
import com.tevnei.shiftplan.shared.UpdateShiftRequest
import com.tevnei.shiftplan.shared.UtcInstant
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import java.sql.SQLException
import java.util.UUID

internal fun Route.shiftRoutes(repositories: Repositories, editGuard: SchedulingEditGuard) {
    route("/shifts") {
        get {
            val from = call.utcQuery("from")
            val to = call.utcQuery("to")
            if (from.value >= to.value) throw invalidRequest("Must be after from.", "to")
            call.respond(repositories.shifts.overlapping(from, to))
        }
        post { createShift(repositories, editGuard) }
        route("/{shiftId}") {
            get {
                val value = repositories.shifts.get(ShiftId(call.uuid("shiftId")))
                    ?: throw notFound("Shift")
                call.respond(value)
            }
            patch { updateShift(repositories, editGuard) }
            delete { deleteShift(repositories) }
        }
    }
}

private suspend fun io.ktor.server.routing.RoutingContext.createShift(
    repositories: Repositories,
    editGuard: SchedulingEditGuard,
) {
    val request = call.receive<CreateShiftRequest>()
    validateShift(request.requiredRoleId, request.startsAt, request.endsAt, request.requiredHeadcount)
    val value = Shift(
        ShiftId(UUID.randomUUID().toString()), request.requiredRoleId,
        request.startsAt, request.endsAt, request.requiredHeadcount,
    )
    editGuard.validateWeek(value)
    repositories.shifts.save(value)
    call.respond(HttpStatusCode.Created, value)
}

private suspend fun io.ktor.server.routing.RoutingContext.updateShift(
    repositories: Repositories,
    editGuard: SchedulingEditGuard,
) {
    val id = ShiftId(call.uuid("shiftId"))
    val request = call.receive<UpdateShiftRequest>()
    if (request.isEmpty) throw invalidRequest("At least one field must be provided.")
    val result = repositories.database.read {
        val current = repositories.shifts.get(id) ?: throw notFound("Shift")
        val updated = current.copy(
            requiredRoleId = request.requiredRoleId ?: current.requiredRoleId,
            startsAt = request.startsAt ?: current.startsAt,
            endsAt = request.endsAt ?: current.endsAt,
            requiredHeadcount = request.requiredHeadcount ?: current.requiredHeadcount,
        )
        validateShift(updated.requiredRoleId, updated.startsAt, updated.endsAt, updated.requiredHeadcount)
        editGuard.ensureShiftEditAllowed(updated)
        updated
    }
    call.respond(result)
}

private val UpdateShiftRequest.isEmpty: Boolean
    get() = listOf(requiredRoleId, startsAt, endsAt, requiredHeadcount).none { it != null }

private suspend fun io.ktor.server.routing.RoutingContext.deleteShift(repositories: Repositories) {
    val id = ShiftId(call.uuid("shiftId"))
    try {
        if (repositories.shifts.delete(id) == 0) throw notFound("Shift")
    } catch (exception: SQLException) {
        throw mapPersistenceFailure(exception, "Shift")
    }
    call.respond(HttpStatusCode.NoContent)
}

private fun validateShift(roleId: String, start: UtcInstant, end: UtcInstant, headcount: Int) {
    validateRoleId(roleId)
    validateInterval(start, end)
    if (headcount <= 0) throw invalidRequest("Must be greater than zero.", "requiredHeadcount")
}
