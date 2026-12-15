package com.tevnei.shiftplan.client

import com.github.ajalt.clikt.testing.test
import com.tevnei.shiftplan.shared.Assignment
import com.tevnei.shiftplan.shared.Availability
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CliAcceptanceTest : HttpTestFixture() {
    private val range = "--from 2030-01-07T09:00:00Z --to 2030-01-07T13:00:00Z"
    private val times = """"startsAt":"2030-01-07T09:00:00Z","endsAt":"2030-01-07T13:00:00Z""""
    private val employee = """{"id":"e","displayName":"Ava","roleIds":[],"active":true,"maxWeeklyMinutes":600}"""
    private val shift = """{"id":"s","requiredRoleId":"cook",$times,"requiredHeadcount":1}"""
    private val availability = """{"id":"v","employeeId":"e",$times}"""
    private val assignment = """{"id":"a","shiftId":"s","employeeId":"e"}"""

    private fun checkOutput(command: String, body: String, expected: String, status: Int = 200) {
        replies.add(status to body)
        val result = ShiftPlan().test("--server $url $command")
        assertEquals(0, result.statusCode, result.output)
        assertEquals("", result.stderr)
        assertTrue(result.stdout.contains(expected), result.stdout)
    }

    @Test
    fun readsShowAsciiTablesAndHealth() {
        checkOutput("", """{"status":"ok","service":"shiftplan-server"}""", "OK  shiftplan-server | ok")
        checkOutput("employee get e", employee, "+-")
        checkOutput("shift get s", shift, "cook")
        checkOutput("shift list $range", "[$shift]", "Needed")
        checkOutput("availability list e $range", "[$availability]", "Availability ID")
        checkOutput("schedule list --week-start 2030-01-07", "[$assignment]", "Assignment ID")
    }

    @Test
    fun writeAcknowledgementsAndOptionalFields() {
        checkOutput("employee create --name Ava --max-weekly-minutes 600", employee, "Created employee e", 201)
        sent("POST /employees", """{"displayName":"Ava","roleIds":[],"maxWeeklyMinutes":600}""")
        checkOutput("employee update e --name Ava", employee, "Updated employee e")
        sent("PATCH /employees/e", """{"displayName":"Ava"}""")
        checkOutput("availability create e $range", availability, "Created availability v", 201)
        checkOutput("availability update e v $range", availability, "Updated availability v")
        checkOutput("shift create --role cook $range", shift, "Created shift s", 201)
        checkOutput("shift update s --role cook", shift, "Updated shift s")
        checkOutput("schedule replace a e", assignment, "Replaced employee on assignment a")
    }

    @Test
    fun headersMatchJsonContractAndOptionalFiltersAreOmitted() {
        checkOutput("schedule list --week-start 2030-01-07", "[]", "No results")
        sent("GET /assignments?weekStart=2030-01-07")
        assertTrue(headers.remove()["accept"].orEmpty().contains("application/json"))
        checkOutput("employee update e --role cook", employee, "Updated employee e")
        sent("PATCH /employees/e", """{"roleIds":["cook"]}""")
        val contentType = headers.remove()["content-type"].orEmpty().single()
        assertEquals("application/json", contentType.substringBefore(';'))
    }

    @Test
    fun mismatchedMediaAndStatusAreRejected() {
        replies.add(201 to "[]")
        assertEquals(6, ShiftPlan().test("--server $url employee list").statusCode)
        responseType = "text/html"
        replies.add(200 to "[]")
        assertEquals(6, ShiftPlan().test("--server $url employee list").statusCode)
    }

    @Test
    fun structuredConflictPreservesRequestIdEvenInJsonMode() {
        replies.add(409 to """{"code":"RESOURCE_IN_USE","message":"In use","details":[],"requestId":"test-42"}""")
        val result = ShiftPlan().test("--server $url --json shift delete s")
        assertEquals(4, result.statusCode)
        assertEquals("", result.stdout)
        assertTrue(result.stderr.contains("RESOURCE_IN_USE: In use"))
        assertTrue(result.stderr.contains("Request ID: test-42"))
    }
}
