package com.tevnei.shiftplan.shared

import kotlinx.serialization.Serializable

@Serializable
data class WeeklyScheduleResponse(
    val weekStart: String,
    val timeZone: String,
    val shifts: List<ScheduledShift>,
)

@Serializable
data class ScheduledShift(
    val shift: Shift,
    val assignments: List<Assignment>,
)

@Serializable
data class WeeklyHoursResponse(
    val weekStart: String,
    val timeZone: String,
    val employees: List<EmployeeHours>,
)

@Serializable
data class EmployeeHours(
    val employeeId: EmployeeId,
    val assignedMinutes: Int,
)

@Serializable
data class UnfilledShiftsResponse(
    val weekStart: String,
    val timeZone: String,
    val shifts: List<UnfilledShift>,
)

@Serializable
data class UnfilledShift(
    val shiftId: ShiftId,
    val requiredRoleId: String,
    val startsAt: UtcInstant,
    val endsAt: UtcInstant,
    val unfilledHeadcount: Int,
)
