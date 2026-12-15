package com.tevnei.shiftplan.server.api

import com.tevnei.shiftplan.shared.ApiErrorCode
import com.tevnei.shiftplan.shared.ApiErrorDetail
import io.ktor.http.HttpStatusCode

/** Exception carrying the stable HTTP error contract for an expected API failure. */
internal class ApiFailure(
    val status: HttpStatusCode,
    val code: ApiErrorCode,
    override val message: String,
    val details: List<ApiErrorDetail> = emptyList(),
) : RuntimeException(message)
