package com.tevnei.shiftplan.client

import com.tevnei.shiftplan.shared.ApiErrorCode
import com.tevnei.shiftplan.shared.CreateAssignmentRequest
import com.tevnei.shiftplan.shared.CreateAvailabilityRequest
import com.tevnei.shiftplan.shared.CreateEmployeeRequest
import com.tevnei.shiftplan.shared.CreateShiftRequest
import com.tevnei.shiftplan.shared.EmployeeId
import com.tevnei.shiftplan.shared.RecommendationRequest
import com.tevnei.shiftplan.shared.ReplaceAssignmentRequest
import com.tevnei.shiftplan.shared.ShiftId
import com.tevnei.shiftplan.shared.UpdateAvailabilityRequest
import com.tevnei.shiftplan.shared.UpdateEmployeeRequest
import com.tevnei.shiftplan.shared.UpdateShiftRequest
import com.tevnei.shiftplan.shared.UtcInstant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.Test

class ShiftPlanClientTest : HttpTestFixture() {
    private val client = ShiftPlanClient(url)
    private val week = LocalDate.parse("2026-12-14")
    private val from = UtcInstant.parse("2026-12-14T09:00:00Z")
    private val to = UtcInstant.parse("2026-12-14T17:00:00Z")
    private val interval = "from=$from&to=$to"
    private val times = """"startsAt":"$from","endsAt":"$to""""
    private val employee = EmployeeId("e")
    private val shift = ShiftId("s")

    @AfterEach
    fun closeClient() = client.close()

    @Test
    fun rejectsEmptyAndRelativeIdsBeforeSending() {
        for (id in listOf("", ".", "..")) {
            assertThrows<IllegalArgumentException> { runBlocking { client.employees.get(EmployeeId(id)) } }
        }
        assertEquals(0, calls.size)
    }

    @Test
    fun unfilteredCallsResumeAfterSuspension() = runBlocking {
        suspend fun <T> delayed(request: suspend () -> List<T>) {
            val result = async(start = CoroutineStart.UNDISPATCHED) { request() }
            assertEquals(false, result.isCompleted)
            replies.add(200 to "[]")
            assertEquals(emptyList<T>(), result.await())
        }
        delayed { client.employees.list() }
        sent("GET /employees")
        delayed { client.scheduling.assignments(week) }
        sent("GET /assignments?weekStart=$week")
        replies.add(200 to """{"weekStart":"$week","timeZone":"UTC","shifts":[]}""")
        assertEquals("UTC", client.reports.weeklySchedule(week).timeZone)
        sent("GET /reports/weekly-schedule?weekStart=$week")
    }

    @Test
    fun employees() = runBlocking {
        val fields = """"displayName":"阿周","roleIds":["cook"],"maxWeeklyMinutes":600"""
        val response = """{"id":"e","active":true,$fields}"""
        replies.add(200 to "[$response]")
        assertEquals("阿周", client.employees.list(false, "cook").single().displayName)
        sent("GET /employees?active=false&roleId=cook")
        replies.add(201 to response)
        assertEquals(employee, client.employees.create(CreateEmployeeRequest("阿周", setOf("cook"), 600)).id)
        sent("POST /employees", "{$fields}")
        replies.add(200 to response)
        assertEquals(employee, client.employees.get(employee).id)
        sent("GET /employees/e")
        replies.add(200 to response.replace("true", "false"))
        assertEquals(false, client.employees.update(employee, UpdateEmployeeRequest(active = false)).active)
        sent("PATCH /employees/e", """{"active":false}""")
        replies.add(204 to "")
        client.employees.delete(employee)
        sent("DELETE /employees/e")
    }

    @Test
    fun availability() = runBlocking {
        val response = """{"id":"a","employeeId":"e",$times}"""
        val path = "/employees/e/availability"
        replies.add(201 to response)
        val created = client.availability.create(employee, CreateAvailabilityRequest(from, to))
        sent("POST $path", "{$times}")
        replies.add(200 to "[$response]")
        assertEquals(created, client.availability.list(employee, from, to).single())
        sent("GET $path?$interval")
        replies.add(200 to response)
        client.availability.update(employee, created.id, UpdateAvailabilityRequest(endsAt = to))
        sent("PATCH $path/a", """{"endsAt":"$to"}""")
        replies.add(204 to "")
        client.availability.delete(employee, created.id)
        sent("DELETE $path/a")
    }

    @Test
    fun shifts() = runBlocking {
        val fields = """"requiredRoleId":"cook",$times,"requiredHeadcount":2"""
        val response = """{"id":"s",$fields}"""
        replies.add(201 to response)
        val created = client.shifts.create(CreateShiftRequest("cook", from, to, 2))
        sent("POST /shifts", "{$fields}")
        replies.add(200 to "[$response]")
        assertEquals(created, client.shifts.list(from, to).single())
        sent("GET /shifts?$interval")
        replies.add(200 to response)
        assertEquals(created, client.shifts.get(shift))
        sent("GET /shifts/s")
        replies.add(200 to response)
        client.shifts.update(shift, UpdateShiftRequest(requiredHeadcount = 2))
        sent("PATCH /shifts/s", """{"requiredHeadcount":2}""")
        replies.add(204 to "")
        client.shifts.delete(shift)
        sent("DELETE /shifts/s")
    }

    @Test
    fun scheduling() = runBlocking {
        val api = client.scheduling
        val fields = """"shiftId":"s","employeeId":"e""""
        val response = """{"id":"a",$fields}"""
        replies.add(200 to """{"shiftId":"s","candidates":[]}""")
        assertEquals(shift, api.recommend(RecommendationRequest(shift, 2)).shiftId)
        sent("POST /scheduling/recommendations", """{"shiftId":"s","limit":2}""")
        replies.add(201 to response)
        val assignment = api.confirm(CreateAssignmentRequest(shift, employee))
        sent("POST /assignments", "{$fields}")
        replies.add(200 to "[$response]")
        assertEquals(assignment, api.assignments(week, employee).single())
        sent("GET /assignments?weekStart=$week&employeeId=e")
        replies.add(200 to response.replace("\"e\"", "\"b\""))
        val replacement = ReplaceAssignmentRequest(EmployeeId("b"))
        assertEquals(replacement.employeeId, api.replace(assignment.id, replacement).employeeId)
        sent("PATCH /assignments/a", """{"employeeId":"b"}""")
        replies.add(204 to "")
        api.cancel(assignment.id)
        sent("DELETE /assignments/a")
    }

    @Test
    fun reports() = runBlocking {
        val fields = """"weekStart":"$week","timeZone":"UTC""""
        replies.add(200 to """{$fields,"shifts":[]}""")
        assertEquals("UTC", client.reports.weeklySchedule(week).timeZone)
        sent("GET /reports/weekly-schedule?weekStart=$week")
        replies.add(200 to """{$fields,"employees":[]}""")
        assertEquals(week.toString(), client.reports.weeklyHours(week).weekStart)
        sent("GET /reports/weekly-hours?weekStart=$week")
        replies.add(200 to """{$fields,"shifts":[]}""")
        assertEquals("UTC", client.reports.unfilledShifts(week).timeZone)
        sent("GET /reports/unfilled-shifts?weekStart=$week")
    }

    @Test
    fun preservesErrorDetailsAndStatus() {
        val detail = """{"field":"employeeId","message":"overlap"}"""
        val error = """{"code":"SCHEDULING_CONFLICT","message":"busy","details":[$detail],"requestId":"r"}"""
        replies.add(409 to error)
        val failure = assertThrows<ClientException.HttpError> {
            runBlocking { client.scheduling.confirm(CreateAssignmentRequest(shift, employee)) }
        }
        assertEquals(409, failure.status.value)
        assertEquals(ApiErrorCode.SCHEDULING_CONFLICT, failure.error?.code)
        assertEquals("r", failure.error?.requestId)
        assertEquals("overlap", failure.error?.details?.single()?.message)
    }

    @Test
    fun distinguishesNonJsonErrorsFromMalformedSuccess() {
        replies.add(502 to "bad gateway")
        val failure = assertThrows<ClientException.HttpError> { runBlocking { client.employees.list() } }
        sent("GET /employees")
        assertEquals(502, failure.status.value)
        assertNull(failure.error)
        replies.add(200 to "{}")
        assertThrows<ClientException.InvalidResponse> { runBlocking { client.health() } }
        assertEquals("GET /health", calls.remove().first)
    }

    @Test
    fun unreachableServer() {
        server.stop(0)
        assertThrows<ClientException.Unavailable> { runBlocking { client.health() } }
    }
}
