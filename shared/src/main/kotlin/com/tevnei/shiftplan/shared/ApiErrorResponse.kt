package com.tevnei.shiftplan.shared

import kotlinx.serialization.Serializable

@Serializable
enum class ApiErrorCode {
    INVALID_REQUEST,
    RESOURCE_NOT_FOUND,
    SCHEDULING_CONFLICT,
    RESOURCE_IN_USE,
    INTERNAL_ERROR,
}

@Serializable
data class ApiErrorResponse(
    val code: ApiErrorCode,
    val message: String,
    val details: List<ApiErrorDetail>,
    val requestId: String? = null,
)

@Serializable
data class ApiErrorDetail(
    val field: String? = null,
    val message: String,
)
