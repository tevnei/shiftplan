package com.tevnei.shiftplan.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class ContractBoundaryTest {
    private val start = UtcInstant.parse("2099-01-05T08:00:00Z")
    private val end = UtcInstant.parse("2099-01-05T09:00:00Z")
    private val explicit = Json { encodeDefaults = true }

    private inline fun <reified T> roundTrip(value: T) {
        for (codec in listOf(Json, explicit)) {
            assertEquals(value, codec.decodeFromString<T>(codec.encodeToString(value)))
        }
    }

    @Test
    fun `patches preserve absent fields and distinguish empty roles from omitted roles`() {
        roundTrip(UpdateEmployeeRequest())
        roundTrip(UpdateEmployeeRequest("Ava", emptySet(), false, 1))
        roundTrip(UpdateShiftRequest())
        roundTrip(UpdateShiftRequest("cook", start, end, 2))
        roundTrip(UpdateAvailabilityRequest())
        roundTrip(UpdateAvailabilityRequest(start, end))
        assertEquals("{}", Json.encodeToString(UpdateEmployeeRequest()))
        assertEquals("""{"roleIds":[]}""", Json.encodeToString(UpdateEmployeeRequest(roleIds = emptySet())))
        assertEquals(UpdateShiftRequest(), Json.decodeFromString<UpdateShiftRequest>("""{"startsAt":null}"""))
    }

    @Test
    fun `default limits headcounts and optional error details survive either wire encoding`() {
        roundTrip(HealthResponse("ok", "shiftplan-server"))
        roundTrip(CreateShiftRequest("cook", start, end))
        roundTrip(RecommendationRequest(ShiftId("s")))
        roundTrip(RecommendationRequest(ShiftId("s"), 1))
        roundTrip(ApiErrorResponse(ApiErrorCode.INVALID_REQUEST, "bad", listOf(ApiErrorDetail(message = "bad"))))
        roundTrip(ApiErrorDetail("role", "bad"))
        val request = Json.decodeFromString<RecommendationRequest>("""{"shiftId":"s"}""")
        assertEquals(DEFAULT_RECOMMENDATION_LIMIT, request.limit)
        val body = """{"requiredRoleId":"cook","startsAt":"$start","endsAt":"$end"}"""
        assertEquals(1, Json.decodeFromString<CreateShiftRequest>(body).requiredHeadcount)
    }

    @Test
    fun `published schedule hours and vacancy payloads agree on IDs times and capacity`() {
        val header = """"weekStart":"2099-01-05","timeZone":"UTC""""
        val interval = """"requiredRoleId":"cook","startsAt":"$start","endsAt":"$end""""
        val assignment = """{"id":"a","employeeId":"e","shiftId":"s"}"""
        val shift = """{"id":"s",$interval,"requiredHeadcount":2}"""
        val schedule = Json.decodeFromString<WeeklyScheduleResponse>(
            """{$header,"shifts":[{"shift":$shift,"assignments":[$assignment]}]}""",
        )
        val hours = Json.decodeFromString<WeeklyHoursResponse>(
            """{$header,"employees":[{"employeeId":"e","assignedMinutes":60}]}""",
        )
        val gaps = Json.decodeFromString<UnfilledShiftsResponse>(
            """{$header,"shifts":[{"shiftId":"s",$interval,"unfilledHeadcount":1}]}""",
        )
        assertEquals("2099-01-05", schedule.weekStart)
        assertEquals("UTC", schedule.timeZone)
        assertEquals(schedule.weekStart, hours.weekStart)
        assertEquals(schedule.weekStart, gaps.weekStart)
        assertEquals(schedule.timeZone, gaps.timeZone)
        assertEquals(schedule.timeZone, hours.timeZone)
        val row = schedule.shifts.single()
        val job = row.assignments.single()
        val gap = gaps.shifts.single()
        assertEquals(AssignmentId("a"), job.id)
        assertEquals(row.shift.id, job.shiftId)
        assertEquals(job.employeeId, hours.employees.single().employeeId)
        assertEquals(60, hours.employees.single().assignedMinutes)
        assertEquals(row.shift.id, gap.shiftId)
        assertEquals(row.shift.requiredRoleId, gap.requiredRoleId)
        assertEquals(row.shift.startsAt, gap.startsAt)
        assertEquals(row.shift.endsAt, gap.endsAt)
        assertEquals(row.shift.requiredHeadcount - row.assignments.size, gap.unfilledHeadcount)
    }

    @Test
    fun `recommendation candidate can be confirmed using the returned identifiers`() {
        val employee = Json.decodeFromString<Employee>(
            """{"id":"e","displayName":"Ava","roleIds":["cook"],"active":true,"maxWeeklyMinutes":120}""",
        )
        val response = Json.decodeFromString<RecommendationResponse>(
            """{"shiftId":"s","candidates":[{"employeeId":"e","rank":1,"assignedMinutesInWeek":60}]}""",
        )
        val candidate = response.candidates.single()
        assertEquals("Ava", employee.displayName)
        assertEquals(setOf("cook"), employee.roleIds)
        assertEquals(true, employee.active)
        assertEquals(1, candidate.rank)
        assertEquals(60, employee.maxWeeklyMinutes - candidate.assignedMinutesInWeek)
        assertEquals(employee.id, candidate.employeeId)
        val request = CreateAssignmentRequest(response.shiftId, candidate.employeeId)
        assertEquals("s", request.shiftId.value)
        assertEquals("e", request.employeeId.value)
    }

    @Test
    fun `invalid calendar and fractional minute inputs fail deserialization`() {
        for (value in listOf("badZ", "2099-01-05T08:00:00.001Z", "2099-01-05T08:00:00+00:00")) {
            assertFailsWith<SerializationException> { Json.decodeFromString<UtcInstant>("\"$value\"") }
        }
    }

    private inline fun <reified T> requireFields() {
        assertFailsWith<SerializationException> { Json.decodeFromString<T>("{}") }
    }

    @Test
    fun `incomplete write requests and resources are rejected before persistence`() {
        requireFields<Employee>()
        requireFields<CreateEmployeeRequest>()
        requireFields<Availability>()
        requireFields<CreateAvailabilityRequest>()
        requireFields<Shift>()
        requireFields<CreateShiftRequest>()
        requireFields<Assignment>()
        requireFields<CreateAssignmentRequest>()
        requireFields<ReplaceAssignmentRequest>()
        requireFields<RecommendationRequest>()
    }

    @Test
    fun `incomplete responses cannot silently become empty reports or successful health checks`() {
        requireFields<HealthResponse>()
        requireFields<ApiErrorResponse>()
        requireFields<ApiErrorDetail>()
        requireFields<RecommendationResponse>()
        requireFields<RecommendedEmployee>()
        requireFields<WeeklyScheduleResponse>()
        requireFields<ScheduledShift>()
        requireFields<WeeklyHoursResponse>()
        requireFields<EmployeeHours>()
        requireFields<UnfilledShiftsResponse>()
        requireFields<UnfilledShift>()
    }
}
