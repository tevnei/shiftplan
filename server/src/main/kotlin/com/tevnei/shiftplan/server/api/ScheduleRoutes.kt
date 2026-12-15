package com.tevnei.shiftplan.server.api

import com.tevnei.shiftplan.server.scheduling.SchedulingService
import com.tevnei.shiftplan.server.scheduling.ScheduleReportService
import com.tevnei.shiftplan.shared.AssignmentId
import com.tevnei.shiftplan.shared.CreateAssignmentRequest
import com.tevnei.shiftplan.shared.RecommendationRequest
import com.tevnei.shiftplan.shared.ReplaceAssignmentRequest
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
import java.time.LocalDate
import com.tevnei.shiftplan.shared.EmployeeId

internal fun Route.scheduleRoutes(service: SchedulingService, reports: ScheduleReportService) {
    route("/scheduling/recommendations") {
        post {
            call.respond(service.recommend(call.receive<RecommendationRequest>()))
        }
    }
    route("/assignments") {
        get {
            val weekStart = call.weekStart()
            val employeeId = call.request.queryParameters["employeeId"]?.let { EmployeeId(parseUuid(it, "employeeId")) }
            call.respond(reports.assignments(weekStart, employeeId))
        }
        post {
            val created = service.confirm(call.receive<CreateAssignmentRequest>())
            call.respond(HttpStatusCode.Created, created)
        }
        route("/{assignmentId}") {
            patch {
                val id = AssignmentId(call.uuid("assignmentId"))
                val request = call.receive<ReplaceAssignmentRequest>()
                call.respond(service.replace(id, request.employeeId))
            }
            delete {
                service.cancel(AssignmentId(call.uuid("assignmentId")))
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
    route("/reports") {
        get("/weekly-schedule") { call.respond(reports.weeklySchedule(call.weekStart())) }
        get("/weekly-hours") { call.respond(reports.weeklyHours(call.weekStart())) }
        get("/unfilled-shifts") { call.respond(reports.unfilledShifts(call.weekStart())) }
    }
}

private fun io.ktor.server.application.ApplicationCall.weekStart(): LocalDate {
    val value = request.queryParameters["weekStart"] ?: throw invalidRequest("weekStart is required.", "weekStart")
    return runCatching { LocalDate.parse(value) }.getOrNull()?.takeIf { it.year in 0..MAX_YEAR }
        ?: throw invalidRequest("Must use YYYY-MM-DD.", "weekStart")
}

private const val MAX_YEAR = 9999
