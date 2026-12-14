package com.tevnei.shiftplan.shared

import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class AssignmentId(val value: String)

@Serializable
data class Assignment(
    val id: AssignmentId,
    val shiftId: ShiftId,
    val employeeId: EmployeeId,
)

@Serializable
data class CreateAssignmentRequest(
    val shiftId: ShiftId,
    val employeeId: EmployeeId,
)

@Serializable
data class ReplaceAssignmentRequest(
    val employeeId: EmployeeId,
)
