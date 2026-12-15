package com.tevnei.shiftplan.server.api

import com.tevnei.shiftplan.shared.UtcInstant

private val ROLE_ID = Regex("[a-z0-9]+(?:-[a-z0-9]+)*")
private const val MIN_WEEKLY_MINUTES = 1
private const val MAX_WEEKLY_MINUTES = 2400

internal fun validateEmployee(name: String, roleIds: Set<String>, weeklyMinutes: Int) {
    if (name.isBlank()) throw invalidRequest("Must not be blank.", "displayName")
    if (weeklyMinutes !in MIN_WEEKLY_MINUTES..MAX_WEEKLY_MINUTES) {
        throw invalidRequest("Must be between 1 and 2400.", "maxWeeklyMinutes")
    }
    roleIds.forEach(::validateRoleId)
}

internal fun validateRoleId(value: String) {
    if (!ROLE_ID.matches(value)) throw invalidRequest("Must be a lower-case role slug.", "roleId")
}

internal fun validateInterval(startsAt: UtcInstant, endsAt: UtcInstant) {
    if (startsAt.value >= endsAt.value) throw invalidRequest("Must be after startsAt.", "endsAt")
}
