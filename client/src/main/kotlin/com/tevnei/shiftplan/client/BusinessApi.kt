package com.tevnei.shiftplan.client

import com.tevnei.shiftplan.shared.Assignment
import com.tevnei.shiftplan.shared.AssignmentId
import com.tevnei.shiftplan.shared.Availability
import com.tevnei.shiftplan.shared.AvailabilityId
import com.tevnei.shiftplan.shared.CreateAssignmentRequest
import com.tevnei.shiftplan.shared.CreateAvailabilityRequest
import com.tevnei.shiftplan.shared.CreateEmployeeRequest
import com.tevnei.shiftplan.shared.CreateShiftRequest
import com.tevnei.shiftplan.shared.Employee
import com.tevnei.shiftplan.shared.EmployeeId
import com.tevnei.shiftplan.shared.RecommendationRequest
import com.tevnei.shiftplan.shared.RecommendationResponse
import com.tevnei.shiftplan.shared.ReplaceAssignmentRequest
import com.tevnei.shiftplan.shared.Shift
import com.tevnei.shiftplan.shared.ShiftId
import com.tevnei.shiftplan.shared.UnfilledShiftsResponse
import com.tevnei.shiftplan.shared.UpdateAvailabilityRequest
import com.tevnei.shiftplan.shared.UpdateEmployeeRequest
import com.tevnei.shiftplan.shared.UpdateShiftRequest
import com.tevnei.shiftplan.shared.UtcInstant
import com.tevnei.shiftplan.shared.WeeklyHoursResponse
import com.tevnei.shiftplan.shared.WeeklyScheduleResponse
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.parameter
import io.ktor.http.encodeURLPathPart
import io.ktor.http.HttpStatusCode
import java.time.LocalDate

class Employees internal constructor(private val api: ApiTransport) {
    suspend fun list(active: Boolean? = null, roleId: String? = null): List<Employee> = api.get("employees") {
        parameter("active", active)
        parameter("roleId", roleId)
    }

    suspend fun get(id: EmployeeId): Employee = api.get("employees/${segment(id.value)}")

    suspend fun create(request: CreateEmployeeRequest): Employee = api.post("employees", request)

    suspend fun update(id: EmployeeId, request: UpdateEmployeeRequest): Employee =
        api.patch("employees/${segment(id.value)}", request)

    suspend fun delete(id: EmployeeId) = api.delete("employees/${segment(id.value)}")
}

class AvailabilityClient internal constructor(private val api: ApiTransport) {
    private fun path(employee: EmployeeId) = "employees/${segment(employee.value)}/availability"

    suspend fun list(employee: EmployeeId, from: UtcInstant, to: UtcInstant): List<Availability> =
        api.get(path(employee)) { interval(from, to) }

    suspend fun create(employee: EmployeeId, request: CreateAvailabilityRequest): Availability =
        api.post(path(employee), request)

    suspend fun update(
        employee: EmployeeId,
        id: AvailabilityId,
        request: UpdateAvailabilityRequest,
    ): Availability = api.patch("${path(employee)}/${segment(id.value)}", request)

    suspend fun delete(employee: EmployeeId, id: AvailabilityId) =
        api.delete("${path(employee)}/${segment(id.value)}")
}

class Shifts internal constructor(private val api: ApiTransport) {
    suspend fun list(from: UtcInstant, to: UtcInstant): List<Shift> = api.get("shifts") { interval(from, to) }

    suspend fun get(id: ShiftId): Shift = api.get("shifts/${segment(id.value)}")

    suspend fun create(request: CreateShiftRequest): Shift = api.post("shifts", request)

    suspend fun update(id: ShiftId, request: UpdateShiftRequest): Shift =
        api.patch("shifts/${segment(id.value)}", request)

    suspend fun delete(id: ShiftId) = api.delete("shifts/${segment(id.value)}")
}

class Scheduling internal constructor(private val api: ApiTransport) {
    suspend fun recommend(request: RecommendationRequest): RecommendationResponse =
        api.post("scheduling/recommendations", request, HttpStatusCode.OK)

    suspend fun assignments(weekStart: LocalDate, employeeId: EmployeeId? = null): List<Assignment> =
        api.get("assignments") {
            parameter("weekStart", weekStart)
            parameter("employeeId", employeeId?.value)
        }

    suspend fun confirm(request: CreateAssignmentRequest): Assignment = api.post("assignments", request)

    suspend fun replace(id: AssignmentId, request: ReplaceAssignmentRequest): Assignment =
        api.patch("assignments/${segment(id.value)}", request)

    suspend fun cancel(id: AssignmentId) = api.delete("assignments/${segment(id.value)}")
}

class Reports internal constructor(private val api: ApiTransport) {
    suspend fun weeklySchedule(weekStart: LocalDate): WeeklyScheduleResponse =
        api.get("reports/weekly-schedule") { parameter("weekStart", weekStart) }

    suspend fun weeklyHours(weekStart: LocalDate): WeeklyHoursResponse =
        api.get("reports/weekly-hours") { parameter("weekStart", weekStart) }

    suspend fun unfilledShifts(weekStart: LocalDate): UnfilledShiftsResponse =
        api.get("reports/unfilled-shifts") { parameter("weekStart", weekStart) }
}

private fun HttpRequestBuilder.interval(from: UtcInstant, to: UtcInstant) {
    parameter("from", from)
    parameter("to", to)
}

private fun segment(value: String): String {
    require(value.isNotEmpty() && value != "." && value != "..") { "Expected a resource ID." }
    return value.encodeURLPathPart()
}
