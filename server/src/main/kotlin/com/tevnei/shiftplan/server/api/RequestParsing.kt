package com.tevnei.shiftplan.server.api

import com.tevnei.shiftplan.shared.UtcInstant
import io.ktor.server.application.ApplicationCall
import java.util.UUID

internal fun ApplicationCall.uuid(name: String): String =
    parameters[name]?.let { parseUuid(it, name) }
        ?: throw invalidRequest("Path parameter is required.", name)

internal fun ApplicationCall.utcQuery(name: String): UtcInstant =
    request.queryParameters[name]?.let { parseUtcInstant(it, name) }
        ?: throw invalidRequest("Query parameter is required.", name)

internal fun parseUuid(value: String, field: String): String {
    val uuid = runCatching { UUID.fromString(value) }.getOrNull()
        ?.takeIf { it.toString() == value.lowercase() }
        ?: throw invalidRequest("Must be a UUID.", field)
    return uuid.toString()
}

private fun parseUtcInstant(value: String, field: String): UtcInstant =
    runCatching { UtcInstant.parse(value) }.getOrNull()
        ?: throw invalidRequest("Must be a whole-minute UTC instant ending in Z.", field)
