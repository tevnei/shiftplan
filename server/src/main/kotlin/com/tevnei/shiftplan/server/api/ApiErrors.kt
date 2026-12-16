package com.tevnei.shiftplan.server.api

import com.tevnei.shiftplan.shared.ApiErrorCode
import com.tevnei.shiftplan.shared.ApiErrorDetail
import com.tevnei.shiftplan.shared.ApiErrorResponse
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.log
import io.ktor.server.response.respond
import java.sql.SQLException
import java.util.UUID

internal suspend fun ApplicationCall.respondFailure(failure: ApiFailure) {
    respond(
        failure.status,
        ApiErrorResponse(failure.code, failure.message, failure.details, UUID.randomUUID().toString()),
    )
}

internal suspend fun ApplicationCall.respondUnexpected(error: Throwable) {
    val requestId = UUID.randomUUID().toString()
    application.log.error("Internal error requestId={} type={}", requestId, error.javaClass.name)
    respond(
        HttpStatusCode.InternalServerError,
        ApiErrorResponse(
            ApiErrorCode.INTERNAL_ERROR,
            "An unexpected server error occurred.",
            emptyList(),
            requestId,
        ),
    )
}

internal fun invalidRequest(message: String, field: String? = null) = ApiFailure(
    HttpStatusCode.BadRequest,
    ApiErrorCode.INVALID_REQUEST,
    "The request is invalid.",
    listOf(ApiErrorDetail(field, message)),
)

internal fun notFound(resource: String) = ApiFailure(
    HttpStatusCode.NotFound,
    ApiErrorCode.RESOURCE_NOT_FOUND,
    "$resource was not found.",
)

internal fun resourceInUse(resource: String) = ApiFailure(
    HttpStatusCode.Conflict,
    ApiErrorCode.RESOURCE_IN_USE,
    "$resource is referenced by another resource.",
)

internal fun mapPersistenceFailure(exception: SQLException, resource: String): ApiFailure =
    if (exception.message?.contains("FOREIGN KEY", ignoreCase = true) == true ||
        exception.message?.contains("UNIQUE", ignoreCase = true) == true
    ) {
        resourceInUse(resource)
    } else {
        ApiFailure(
            HttpStatusCode.InternalServerError,
            ApiErrorCode.INTERNAL_ERROR,
            "An unexpected server error occurred.",
        )
    }
