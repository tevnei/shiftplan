package com.tevnei.shiftplan.shared

import kotlinx.serialization.Serializable

const val DEFAULT_RECOMMENDATION_LIMIT = 5

@Serializable
data class RecommendationRequest(
    val shiftId: ShiftId,
    val limit: Int = DEFAULT_RECOMMENDATION_LIMIT,
)

@Serializable
data class RecommendedEmployee(
    val employeeId: EmployeeId,
    val assignedMinutesInWeek: Int,
    val rank: Int,
)

@Serializable
data class RecommendationResponse(
    val shiftId: ShiftId,
    val candidates: List<RecommendedEmployee>,
)
