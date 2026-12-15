package com.tevnei.shiftplan.server.api

import com.tevnei.shiftplan.server.persistence.Repositories
import com.tevnei.shiftplan.server.scheduling.SchedulingEditGuard
import com.tevnei.shiftplan.shared.CreateEmployeeRequest
import com.tevnei.shiftplan.shared.Employee
import com.tevnei.shiftplan.shared.EmployeeId
import com.tevnei.shiftplan.shared.UpdateEmployeeRequest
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

internal fun Route.employeeRoutes(repositories: Repositories, editGuard: SchedulingEditGuard) {
    route("/employees") {
        get {
            val active = call.request.queryParameters["active"]?.let(::parseActiveFilter)
            val roleId = call.request.queryParameters["roleId"]
            if (roleId != null) validateRoleId(roleId)
            call.respond(repositories.employees.find(active, roleId))
        }
        post {
            val request = call.receive<CreateEmployeeRequest>()
            validateEmployee(request.displayName, request.roleIds, request.maxWeeklyMinutes)
            val employee = Employee(
                EmployeeId(UUID.randomUUID().toString()),
                request.displayName.trim(),
                request.roleIds,
                true,
                request.maxWeeklyMinutes,
            )
            repositories.employees.save(employee)
            call.respond(HttpStatusCode.Created, employee)
        }
        route("/{employeeId}") {
            get {
                val employee = repositories.employees.get(EmployeeId(call.uuid("employeeId")))
                    ?: throw notFound("Employee")
                call.respond(employee)
            }
            patch { updateEmployee(repositories, editGuard) }
            delete { deleteEmployee(repositories) }
            availabilityRoutes(repositories, editGuard)
        }
    }
}

private fun parseActiveFilter(value: String) = value.toBooleanStrictOrNull()
    ?: throw invalidRequest("Must be true or false.", "active")

private suspend fun io.ktor.server.routing.RoutingContext.updateEmployee(
    repositories: Repositories,
    editGuard: SchedulingEditGuard,
) {
    val id = EmployeeId(call.uuid("employeeId"))
    val request = call.receive<UpdateEmployeeRequest>()
    if (request.isEmpty) throw invalidRequest("At least one field must be provided.")
    val result = repositories.database.read {
        val current = repositories.employees.get(id) ?: throw notFound("Employee")
        val updated = current.copy(
            displayName = request.displayName?.trim() ?: current.displayName,
            roleIds = request.roleIds ?: current.roleIds,
            active = request.active ?: current.active,
            maxWeeklyMinutes = request.maxWeeklyMinutes ?: current.maxWeeklyMinutes,
        )
        validateEmployee(updated.displayName, updated.roleIds, updated.maxWeeklyMinutes)
        editGuard.ensureEmployeeEditAllowed(updated)
        updated
    }
    call.respond(result)
}

private val UpdateEmployeeRequest.isEmpty: Boolean
    get() = listOf(displayName, roleIds, active, maxWeeklyMinutes).none { it != null }

private suspend fun io.ktor.server.routing.RoutingContext.deleteEmployee(repositories: Repositories) {
    val id = EmployeeId(call.uuid("employeeId"))
    try {
        if (repositories.employees.delete(id) == 0) throw notFound("Employee")
    } catch (exception: SQLException) {
        throw mapPersistenceFailure(exception, "Employee")
    }
    call.respond(HttpStatusCode.NoContent)
}
