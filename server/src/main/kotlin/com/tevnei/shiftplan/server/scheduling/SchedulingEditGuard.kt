package com.tevnei.shiftplan.server.scheduling

import com.tevnei.shiftplan.domain.SchedulingContext
import com.tevnei.shiftplan.domain.SchedulingEngine
import com.tevnei.shiftplan.domain.SchedulingViolation
import com.tevnei.shiftplan.server.api.ApiFailure
import com.tevnei.shiftplan.server.persistence.Repositories
import com.tevnei.shiftplan.server.persistence.SqliteDatabase
import com.tevnei.shiftplan.shared.ApiErrorCode
import com.tevnei.shiftplan.shared.ApiErrorDetail
import com.tevnei.shiftplan.shared.Availability
import com.tevnei.shiftplan.shared.AvailabilityId
import com.tevnei.shiftplan.shared.Employee
import com.tevnei.shiftplan.shared.Shift
import io.ktor.http.HttpStatusCode
import java.time.DayOfWeek
import java.time.Instant
import java.time.temporal.TemporalAdjusters
import java.time.ZoneId

internal class SchedulingEditGuard(
    private val database: SqliteDatabase,
    private val repositories: Repositories,
    private val engine: SchedulingEngine,
    private val zone: ZoneId,
) {
    fun ensureEmployeeEditAllowed(updated: Employee) = database.transaction { connection ->
        val context = snapshot(connection)
        val changed = context.copy(employees = context.employees.map { if (it.id == updated.id) updated else it })
        validateAffectedAssignments(changed, updated.id.value)
        repositories.employees.save(connection, updated)
    }

    fun validateWeek(shift: Shift) {
        val nextMonday = shift.startsAt.value.atZone(zone).toLocalDate()
            .with(TemporalAdjusters.next(DayOfWeek.MONDAY)).atStartOfDay(zone).toInstant()
        if (shift.endsAt.value > nextMonday) {
            throw ApiFailure(
                HttpStatusCode.Conflict, ApiErrorCode.SCHEDULING_CONFLICT,
                "A shift cannot cross a business week.",
                listOf(ApiErrorDetail("endsAt", "SHIFT_CROSSES_BUSINESS_WEEK")),
            )
        }
    }

    fun ensureShiftEditAllowed(updated: Shift) = database.transaction { connection ->
        val context = snapshot(connection)
        validateWeek(updated)
        val original = context.shifts.first { it.id == updated.id }
        ensureMutable(original, context)
        ensureMutable(updated, context)
        val changed = context.copy(shifts = context.shifts.map { if (it.id == updated.id) updated else it })
        val assignments = context.assignments.filter { it.shiftId == updated.id }
        if (assignments.size > updated.requiredHeadcount) {
            fail("requiredHeadcount", "Cannot reduce below confirmed assignments.")
        }
        assignments.forEach { assignment ->
            validateAffectedAssignments(changed, assignment.employeeId.value, original)
        }
        repositories.shifts.save(connection, updated)
    }

    fun ensureAvailabilityEditAllowed(updated: Availability) = database.transaction { connection ->
        val context = snapshot(connection)
        val availabilities = context.availabilities.map { if (it.id == updated.id) updated else it }
        val changed = context.copy(availabilities = availabilities)
        validateAffectedAssignments(changed, updated.employeeId.value)
        repositories.availabilities.save(connection, updated)
    }

    fun ensureAvailabilityDeleteAllowed(id: AvailabilityId) = database.transaction { connection ->
        val context = snapshot(connection)
        val availability = context.availabilities.firstOrNull { it.id == id }
            ?: throw ApiFailure(HttpStatusCode.NotFound, ApiErrorCode.RESOURCE_NOT_FOUND, "Availability was not found.")
        val changed = context.copy(availabilities = context.availabilities.filterNot { it.id == id })
        validateAffectedAssignments(changed, availability.employeeId.value)
        repositories.availabilities.delete(connection, id)
    }

    private fun validateAffectedAssignments(
        changed: SchedulingContext,
        employeeId: String,
        original: Shift? = null,
    ) {
        val now = Instant.now()
        val employee = changed.employees.first { it.id.value == employeeId }
        val assignments = changed.assignments.filter { it.employeeId.value == employeeId }
        assignments.forEach { assignment ->
            val shift = changed.shifts.first { it.id == assignment.shiftId }
            val wasUpcoming = original?.id == shift.id && original.endsAt.value > now
            if (wasUpcoming || shift.endsAt.value > now) {
                val violations = engine.validateAssignment(employee, shift, changed, assignment.id.value).violations
                val reassigned = original?.id == shift.id &&
                    original.copy(requiredHeadcount = shift.requiredHeadcount) != shift
                ensureValid(violations, reassigned)
            }
        }
    }

    private fun snapshot(connection: java.sql.Connection) = SchedulingContext(
        repositories.employees.all(connection), repositories.availabilities.all(connection),
        repositories.shifts.all(connection), repositories.assignments.all(connection), zone,
    )

    private fun ensureValid(violations: Set<SchedulingViolation>, reassigned: Boolean) {
        // Deactivation blocks new assignments but preserves existing ones.
        val conflicts = if (reassigned) violations else violations - SchedulingViolation.EMPLOYEE_INACTIVE
        if (conflicts.isNotEmpty()) fail("assignment", conflicts.joinToString())
    }

    private fun fail(field: String, message: String): Nothing = throw ApiFailure(
        HttpStatusCode.Conflict,
        ApiErrorCode.SCHEDULING_CONFLICT,
        "The change would invalidate a future confirmed assignment.",
        listOf(ApiErrorDetail(field, message)),
    )
}
