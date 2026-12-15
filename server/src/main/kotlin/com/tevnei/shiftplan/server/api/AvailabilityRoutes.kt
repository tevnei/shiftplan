package com.tevnei.shiftplan.server.api

import com.tevnei.shiftplan.server.persistence.Repositories
import com.tevnei.shiftplan.server.scheduling.SchedulingEditGuard
import com.tevnei.shiftplan.shared.Availability
import com.tevnei.shiftplan.shared.AvailabilityId
import com.tevnei.shiftplan.shared.CreateAvailabilityRequest
import com.tevnei.shiftplan.shared.EmployeeId
import com.tevnei.shiftplan.shared.UpdateAvailabilityRequest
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
import java.util.UUID

internal fun Route.availabilityRoutes(repositories: Repositories, editGuard: SchedulingEditGuard) {
    route("/availability") {
        get { listAvailability(repositories) }
        post {
            val employeeId = EmployeeId(call.uuid("employeeId"))
            val request = call.receive<CreateAvailabilityRequest>()
            validateInterval(request.startsAt, request.endsAt)
            val value = Availability(
                AvailabilityId(UUID.randomUUID().toString()), employeeId, request.startsAt, request.endsAt,
            )
            repositories.database.transaction { connection ->
                if (repositories.employees.get(employeeId) == null) throw notFound("Employee")
                repositories.availabilities.save(connection, value)
            }
            call.respond(HttpStatusCode.Created, value)
        }
        route("/{availabilityId}") {
            patch { updateAvailability(repositories, editGuard) }
            delete { deleteAvailability(repositories, editGuard) }
        }
    }
}

private suspend fun io.ktor.server.routing.RoutingContext.listAvailability(repositories: Repositories) {
    val employeeId = requireEmployee(repositories)
    val from = call.utcQuery("from")
    val to = call.utcQuery("to")
    if (from.value >= to.value) throw invalidRequest("Must be after from.", "to")
    call.respond(
        repositories.availabilities.byEmployee(employeeId)
            .filter { it.startsAt.value < to.value && it.endsAt.value > from.value },
    )
}

private suspend fun io.ktor.server.routing.RoutingContext.updateAvailability(
    repositories: Repositories,
    editGuard: SchedulingEditGuard,
) {
    val employeeId = requireEmployee(repositories)
    val id = AvailabilityId(call.uuid("availabilityId"))
    val request = call.receive<UpdateAvailabilityRequest>()
    if (request.startsAt == null && request.endsAt == null) {
        throw invalidRequest("At least one field must be provided.")
    }
    val result = repositories.database.read {
        val current = repositories.availabilities.get(id)
            ?.takeIf { it.employeeId == employeeId } ?: throw notFound("Availability")
        val updated = current.copy(
            startsAt = request.startsAt ?: current.startsAt,
            endsAt = request.endsAt ?: current.endsAt,
        )
        validateInterval(updated.startsAt, updated.endsAt)
        editGuard.ensureAvailabilityEditAllowed(updated)
        updated
    }
    call.respond(result)
}

private suspend fun io.ktor.server.routing.RoutingContext.deleteAvailability(
    repositories: Repositories,
    editGuard: SchedulingEditGuard,
) {
    val employeeId = requireEmployee(repositories)
    val id = AvailabilityId(call.uuid("availabilityId"))
    val current = repositories.availabilities.get(id)
        ?.takeIf { it.employeeId == employeeId } ?: throw notFound("Availability")
    editGuard.ensureAvailabilityDeleteAllowed(current.id)
    call.respond(HttpStatusCode.NoContent)
}

private fun io.ktor.server.routing.RoutingContext.requireEmployee(repositories: Repositories): EmployeeId {
    val id = EmployeeId(call.uuid("employeeId"))
    if (repositories.employees.get(id) == null) throw notFound("Employee")
    return id
}
