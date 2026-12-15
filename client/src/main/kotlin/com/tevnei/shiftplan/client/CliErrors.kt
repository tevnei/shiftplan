package com.tevnei.shiftplan.client

import com.github.ajalt.clikt.core.CliktError
import io.ktor.http.HttpStatusCode

private const val INPUT = 1
private const val NOT_FOUND = 3
private const val CONFLICT = 4
private const val UNAVAILABLE = 5
private const val SERVER = 6

internal fun ClientException.cliError(): CliktError = when (this) {
    is ClientException.Unavailable ->
        CliktError("Cannot reach ShiftPlan. Check --server and connectivity.", this, UNAVAILABLE)
    is ClientException.InvalidResponse -> CliktError("Invalid server response (HTTP $status).", this, SERVER)
    is ClientException.HttpError -> {
        val code = when (status) {
            HttpStatusCode.BadRequest -> INPUT
            HttpStatusCode.NotFound -> NOT_FOUND
            HttpStatusCode.Conflict -> CONFLICT
            else -> SERVER
        }
        val text = buildString {
            append(error?.code?.name ?: "HTTP ${status.value}")
            append(": ")
            append(error?.message?.clean() ?: status.description)
            error?.details?.forEach {
                append("\n  ${it.field?.clean() ?: "Request"}: ${it.message.clean()}")
            }
            error?.requestId?.let { append("\n  Request ID: ${it.clean()}") }
        }
        CliktError(text, this, code)
    }
}

internal fun String.clean() = map { if (it.isISOControl()) ' ' else it }.joinToString("")
