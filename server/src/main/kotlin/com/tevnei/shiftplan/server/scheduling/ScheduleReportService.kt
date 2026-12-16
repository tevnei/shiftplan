package com.tevnei.shiftplan.server.scheduling

import com.tevnei.shiftplan.server.api.ApiFailure
import com.tevnei.shiftplan.server.persistence.Repositories
import com.tevnei.shiftplan.shared.ApiErrorCode
import com.tevnei.shiftplan.shared.ApiErrorDetail
import com.tevnei.shiftplan.shared.Assignment
import com.tevnei.shiftplan.shared.EmployeeId
import com.tevnei.shiftplan.shared.EmployeeHours
import com.tevnei.shiftplan.shared.ScheduledShift
import com.tevnei.shiftplan.shared.UnfilledShift
import com.tevnei.shiftplan.shared.UnfilledShiftsResponse
import com.tevnei.shiftplan.shared.WeeklyHoursResponse
import com.tevnei.shiftplan.shared.WeeklyScheduleResponse
import io.ktor.http.HttpStatusCode
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

internal class ScheduleReportService(
    private val repositories: Repositories,
    private val zone: ZoneId,
) {
    fun assignments(weekStart: LocalDate, employeeId: EmployeeId?): List<Assignment> =
        repositories.database.read {
            val (start, end) = weekBounds(weekStart)
            val shifts = repositories.shifts.all().filter { it.startsAt.value >= start && it.startsAt.value < end }
            val shiftIds = shifts.mapTo(HashSet()) { it.id }
            repositories.assignments.all().filter {
                it.shiftId in shiftIds && (employeeId == null || it.employeeId == employeeId)
            }
        }

    fun weeklySchedule(weekStart: LocalDate): WeeklyScheduleResponse = repositories.database.read {
        val (start, end) = weekBounds(weekStart)
        val assignments = repositories.assignments.all().groupBy { it.shiftId }
        val shifts = repositories.shifts.all().filter { it.startsAt.value >= start && it.startsAt.value < end }
        val scheduledShifts = shifts.map { ScheduledShift(it, assignments[it.id].orEmpty()) }
        WeeklyScheduleResponse(weekStart.toString(), zone.id, scheduledShifts)
    }

    fun weeklyHours(weekStart: LocalDate): WeeklyHoursResponse = repositories.database.read {
        val (start, end) = weekBounds(weekStart)
        val shifts = repositories.shifts.all().associateBy { it.id }
        val ended = mutableSetOf<EmployeeId>()
        val now = java.time.Instant.now()
        val minutes = repositories.assignments.all().mapNotNull { assignment ->
            shifts[assignment.shiftId]?.takeIf { it.startsAt.value >= start && it.startsAt.value < end }
                ?.let {
                    if (it.endsAt.value <= now) ended.add(assignment.employeeId)
                    assignment.employeeId to Duration.between(it.startsAt.value, it.endsAt.value).toMinutes().toInt()
                }
        }.groupBy({ it.first }, { it.second }).mapValues { (_, values) -> values.sum() }
        val employees = repositories.employees.all().filter { it.active || it.id in ended }
            .map { EmployeeHours(it.id, minutes[it.id] ?: 0) }
        WeeklyHoursResponse(weekStart.toString(), zone.id, employees)
    }

    fun unfilledShifts(weekStart: LocalDate): UnfilledShiftsResponse = repositories.database.read {
        val (start, end) = weekBounds(weekStart)
        val assignments = repositories.assignments.all().groupingBy { it.shiftId }.eachCount()
        val shifts = repositories.shifts.all().asSequence()
            .filter { it.startsAt.value >= start && it.startsAt.value < end }
            .mapNotNull { shift ->
                val unfilled = (shift.requiredHeadcount - (assignments[shift.id] ?: 0)).coerceAtLeast(0)
                if (unfilled == 0) null else UnfilledShift(
                    shift.id, shift.requiredRoleId, shift.startsAt, shift.endsAt, unfilled,
                )
            }.toList()
        UnfilledShiftsResponse(weekStart.toString(), zone.id, shifts)
    }

    private fun weekBounds(weekStart: LocalDate): Pair<java.time.Instant, java.time.Instant> {
        if (weekStart.dayOfWeek.value != 1) throw invalidReportWeek()
        val end = weekStart.plusDays(DAYS_PER_WEEK).atStartOfDay(zone).toInstant()
        return weekStart.atStartOfDay(zone).toInstant() to end
    }

    private companion object {
        const val DAYS_PER_WEEK = 7L
    }
}

private fun invalidReportWeek() = ApiFailure(
    HttpStatusCode.BadRequest,
    ApiErrorCode.INVALID_REQUEST,
    "The request is invalid.",
    listOf(ApiErrorDetail("weekStart", "Must be a Monday.")),
)
