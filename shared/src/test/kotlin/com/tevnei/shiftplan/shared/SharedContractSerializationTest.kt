package com.tevnei.shiftplan.shared

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val TEST_ASSIGNED_MINUTES = 120
private const val TEST_REPORTED_MINUTES = 240

class SharedContractSerializationTest {
    private val json = Json

    @Test
    fun `employee contract round trips with stable JSON field names`() {
        val employee = Employee(
            id = EmployeeId("emp-1"),
            displayName = "Ava Chen",
            roleIds = setOf("barista", "cashier"),
            active = true,
            maxWeeklyMinutes = 1_200,
        )

        val encoded = json.encodeToString(employee)
        val decoded = json.decodeFromString<Employee>(encoded)

        assertEquals(employee, decoded)
        val employeeJson = json.parseToJsonElement(encoded).jsonObject
        assertEquals("emp-1", employeeJson["id"]?.jsonPrimitive?.content)
        assertEquals("true", employeeJson["active"]?.jsonPrimitive?.content)
    }

    @Test
    fun `availability shift and assignment contracts round trip`() {
        val start = UtcInstant.parse("2026-12-14T09:00:00Z")
        val end = UtcInstant.parse("2026-12-14T13:00:00Z")
        val availability = Availability(AvailabilityId("av-1"), EmployeeId("emp-1"), start, end)
        val shift = Shift(ShiftId("shift-1"), "barista", start, end, requiredHeadcount = 1)
        val assignment = Assignment(AssignmentId("assign-1"), shift.id, EmployeeId("emp-1"))

        assertEquals(availability, json.decodeFromString<Availability>(json.encodeToString(availability)))
        assertEquals(shift, json.decodeFromString<Shift>(json.encodeToString(shift)))
        assertEquals(assignment, json.decodeFromString<Assignment>(json.encodeToString(assignment)))
        val shiftJson = json.parseToJsonElement(json.encodeToString(shift)).jsonObject
        assertEquals("1", shiftJson["requiredHeadcount"]?.jsonPrimitive?.content)
    }

    @Test
    fun `request recommendation and error DTOs round trip`() {
        val request = CreateShiftRequest(
            requiredRoleId = "barista",
            startsAt = UtcInstant.parse("2026-12-14T09:00:00Z"),
            endsAt = UtcInstant.parse("2026-12-14T13:00:00Z"),
        )
        val recommendation = RecommendationResponse(
            ShiftId("shift-1"),
            listOf(RecommendedEmployee(
                EmployeeId("emp-1"),
                assignedMinutesInWeek = TEST_ASSIGNED_MINUTES,
                rank = 1,
            )),
        )
        val error = ApiErrorResponse(
            ApiErrorCode.SCHEDULING_CONFLICT,
            "Employee is not available for the entire shift.",
            listOf(ApiErrorDetail("employeeId", "Availability does not cover the shift.")),
            requestId = "req-1",
        )

        assertEquals(request, json.decodeFromString<CreateShiftRequest>(json.encodeToString(request)))
        assertEquals(recommendation, json.decodeFromString<RecommendationResponse>(json.encodeToString(recommendation)))
        assertEquals(error, json.decodeFromString<ApiErrorResponse>(json.encodeToString(error)))
        val emptyDetailsError = ApiErrorResponse(ApiErrorCode.INVALID_REQUEST, "Invalid request.", emptyList())
        val errorJson = json.parseToJsonElement(json.encodeToString(emptyDetailsError)).jsonObject
        assertEquals("[]", errorJson["details"].toString())
    }

    @Test
    fun `all write request DTOs round trip`() {
        val instant = UtcInstant.parse("2026-12-14T09:00:00Z")

        assertRoundTrip(CreateEmployeeRequest("Ava Chen", setOf("barista"), maxWeeklyMinutes = 1_200))
        assertRoundTrip(UpdateEmployeeRequest(active = false))
        assertRoundTrip(CreateAvailabilityRequest(instant, instant))
        assertRoundTrip(UpdateAvailabilityRequest(startsAt = instant))
        assertRoundTrip(UpdateShiftRequest(requiredHeadcount = 2))
        assertRoundTrip(CreateAssignmentRequest(ShiftId("shift-1"), EmployeeId("emp-1")))
        assertRoundTrip(ReplaceAssignmentRequest(EmployeeId("emp-2")))
        assertRoundTrip(RecommendationRequest(ShiftId("shift-1")))
    }

    @Test
    fun `report response DTOs round trip`() {
        val start = UtcInstant.parse("2026-12-14T09:00:00Z")
        val end = UtcInstant.parse("2026-12-14T13:00:00Z")
        val shift = Shift(ShiftId("shift-1"), "barista", start, end, requiredHeadcount = 1)
        val assignment = Assignment(AssignmentId("assign-1"), shift.id, EmployeeId("emp-1"))

        assertRoundTrip(WeeklyScheduleResponse("2026-12-14", "UTC", listOf(ScheduledShift(shift, listOf(assignment)))))
        assertRoundTrip(WeeklyHoursResponse(
            "2026-12-14",
            "UTC",
            listOf(EmployeeHours(EmployeeId("emp-1"), TEST_REPORTED_MINUTES)),
        ))
        assertRoundTrip(UnfilledShiftsResponse(
            "2026-12-14",
            "UTC",
            listOf(UnfilledShift(shift.id, shift.requiredRoleId, start, end, unfilledHeadcount = 1)),
        ))
    }

    @Test
    fun `UTC instant serializes canonically and rejects offset timestamps`() {
        val instant = UtcInstant(Instant.parse("2026-12-14T09:00:00Z"))

        assertEquals("\"2026-12-14T09:00:00Z\"", json.encodeToString(instant))
        assertEquals(instant, json.decodeFromString<UtcInstant>("\"2026-12-14T09:00:00Z\""))
        assertFailsWith<SerializationException> {
            json.decodeFromString<UtcInstant>("\"2026-12-14T17:00:00+08:00\"")
        }
        assertFailsWith<SerializationException> {
            json.decodeFromString<UtcInstant>("\"2026-12-14T09:00:30Z\"")
        }
        assertFailsWith<IllegalArgumentException> {
            UtcInstant(Instant.parse("2026-12-14T09:00:30Z"))
        }
    }

    private inline fun <reified T> assertRoundTrip(value: T) {
        assertEquals(value, json.decodeFromString<T>(json.encodeToString(value)))
    }
}
