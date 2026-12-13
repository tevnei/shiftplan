package com.tevnei.shiftplan.shared

import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class StaffId(val value: String)

@Serializable
data class StaffMember(
    val id: StaffId,
    val displayName: String,
    val active: Boolean = true,
)
