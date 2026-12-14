package com.tevnei.shiftplan.shared

import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class EmployeeId(val value: String)

@Serializable
data class Employee(
    val id: EmployeeId,
    val displayName: String,
    val roleIds: Set<String>,
    val active: Boolean,
    val maxWeeklyMinutes: Int,
)

@Serializable
data class CreateEmployeeRequest(
    val displayName: String,
    val roleIds: Set<String>,
    val maxWeeklyMinutes: Int,
)

@Serializable
data class UpdateEmployeeRequest(
    val displayName: String? = null,
    val roleIds: Set<String>? = null,
    val active: Boolean? = null,
    val maxWeeklyMinutes: Int? = null,
)
