package com.tevnei.shiftplan.shared

import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class ShiftId(val value: String)

@Serializable
data class Shift(
    val id: ShiftId,
    val requiredRoleId: String,
    val startsAt: UtcInstant,
    val endsAt: UtcInstant,
    val requiredHeadcount: Int,
)

@Serializable
data class CreateShiftRequest(
    val requiredRoleId: String,
    val startsAt: UtcInstant,
    val endsAt: UtcInstant,
    val requiredHeadcount: Int = 1,
)

@Serializable
data class UpdateShiftRequest(
    val requiredRoleId: String? = null,
    val startsAt: UtcInstant? = null,
    val endsAt: UtcInstant? = null,
    val requiredHeadcount: Int? = null,
)
