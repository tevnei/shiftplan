package com.tevnei.shiftplan.shared

import kotlinx.serialization.Serializable

/** Stable API contract shared by the server and CLI. */
@Serializable
data class HealthResponse(val status: String, val service: String)
