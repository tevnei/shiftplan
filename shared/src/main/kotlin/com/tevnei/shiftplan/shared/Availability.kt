package com.tevnei.shiftplan.shared

import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class AvailabilityId(val value: String)

@Serializable
data class Availability(
    val id: AvailabilityId,
    val employeeId: EmployeeId,
    val startsAt: UtcInstant,
    val endsAt: UtcInstant,
)

@Serializable
data class CreateAvailabilityRequest(
    val startsAt: UtcInstant,
    val endsAt: UtcInstant,
)

@Serializable
data class UpdateAvailabilityRequest(
    val startsAt: UtcInstant? = null,
    val endsAt: UtcInstant? = null,
)
