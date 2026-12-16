package com.tevnei.shiftplan.server.scheduling

import com.tevnei.shiftplan.domain.SchedulingContext
import com.tevnei.shiftplan.domain.SchedulingEngine
import com.tevnei.shiftplan.domain.SchedulingViolation
import com.tevnei.shiftplan.server.api.ApiFailure
import com.tevnei.shiftplan.server.api.parseUuid
import com.tevnei.shiftplan.server.persistence.Repositories
import com.tevnei.shiftplan.server.persistence.SqliteDatabase
import com.tevnei.shiftplan.shared.ApiErrorCode
import com.tevnei.shiftplan.shared.ApiErrorDetail
import com.tevnei.shiftplan.shared.Assignment
import com.tevnei.shiftplan.shared.AssignmentId
import com.tevnei.shiftplan.shared.CreateAssignmentRequest
import com.tevnei.shiftplan.shared.EmployeeId
import com.tevnei.shiftplan.shared.RecommendationRequest
import com.tevnei.shiftplan.shared.RecommendationResponse
import com.tevnei.shiftplan.shared.Shift
import io.ktor.http.HttpStatusCode
import java.sql.Connection
import java.time.ZoneId
import java.util.UUID

class SchedulingService(
    private val database: SqliteDatabase,
    private val repositories: Repositories,
    private val engine: SchedulingEngine = SchedulingEngine(),
    private val zone: ZoneId = ZoneId.of(System.getenv("SHIFTPLAN_TIME_ZONE") ?: "UTC"),
) {
    fun recommend(request: RecommendationRequest): RecommendationResponse {
        if (request.limit !in MIN_RECOMMENDATION_LIMIT..MAX_RECOMMENDATION_LIMIT) {
            throw invalid("limit", "Must be between 1 and 100.")
        }
        val shiftId = parseUuid(request.shiftId.value, "shiftId")
        val snapshot = database.read(::snapshot)
        val shift = snapshot.shifts.firstOrNull { it.id.value == shiftId } ?: throw missing("Shift")
        return RecommendationResponse(shift.id, engine.recommend(shift, snapshot, request.limit))
    }

    fun confirm(request: CreateAssignmentRequest): Assignment = database.transaction { connection ->
        val shiftId = parseUuid(request.shiftId.value, "shiftId")
        val employeeId = parseUuid(request.employeeId.value, "employeeId")
        val context = snapshot(connection)
        val shift = context.shifts.firstOrNull { it.id.value == shiftId } ?: throw missing("Shift")
        val employee = context.employees.firstOrNull { it.id.value == employeeId } ?: throw missing("Employee")
        ensureMutable(shift, context)
        validate(engine.validateAssignment(employee, shift, context).violations)
        Assignment(AssignmentId(UUID.randomUUID().toString()), shift.id, employee.id).also {
            repositories.assignments.save(connection, it)
        }
    }

    fun replace(id: AssignmentId, employeeId: EmployeeId): Assignment = database.transaction { connection ->
        val replacement = EmployeeId(parseUuid(employeeId.value, "employeeId"))
        val context = snapshot(connection)
        val assignment = repositories.assignments.get(connection, id) ?: throw missing("Assignment")
        val shift = context.shifts.firstOrNull { it.id == assignment.shiftId } ?: throw missing("Shift")
        val employee = context.employees.firstOrNull { it.id == replacement } ?: throw missing("Employee")
        ensureMutable(shift, context)
        validate(engine.validateReplacement(id.value, employee, shift, context).violations)
        assignment.copy(employeeId = employee.id).also { repositories.assignments.replace(connection, it) }
    }

    fun cancel(id: AssignmentId) = database.transaction { connection ->
        val context = snapshot(connection)
        if (!engine.validateCancellation(id.value, context).isValid) throw missing("Assignment")
        val assignment = context.assignments.first { it.id == id }
        ensureMutable(context.shifts.first { it.id == assignment.shiftId }, context)
        repositories.assignments.delete(connection, id)
    }

    private fun snapshot(connection: Connection) = SchedulingContext(
        repositories.employees.all(connection), repositories.availabilities.all(connection),
        repositories.shifts.all(connection), repositories.assignments.all(connection), zone,
    )

    private fun missing(name: String) = ApiFailure(HttpStatusCode.NotFound, ApiErrorCode.RESOURCE_NOT_FOUND,
        "$name was not found.")

    private fun invalid(field: String, message: String) = ApiFailure(
        HttpStatusCode.BadRequest, ApiErrorCode.INVALID_REQUEST, "The request is invalid.",
        listOf(ApiErrorDetail(field, message)),
    )

    private companion object {
        const val MIN_RECOMMENDATION_LIMIT = 1
        const val MAX_RECOMMENDATION_LIMIT = 100
    }
}

private fun validate(violations: Set<SchedulingViolation>) {
    if (violations.isNotEmpty()) throw ApiFailure(
        HttpStatusCode.Conflict, ApiErrorCode.SCHEDULING_CONFLICT, "The scheduling rules prevent this operation.",
        listOf(ApiErrorDetail("employeeId", violations.joinToString())),
    )
}

internal fun ensureMutable(shift: Shift, context: SchedulingContext) {
    if (shift.endsAt.value <= java.time.Instant.now() && context.assignments.any { it.shiftId == shift.id }) {
        throw ApiFailure(
            HttpStatusCode.Conflict, ApiErrorCode.SCHEDULING_CONFLICT,
            "An ended shift with confirmed assignments is read-only.",
            listOf(ApiErrorDetail("shiftId", "HISTORICAL_ASSIGNMENT")),
        )
    }
}
