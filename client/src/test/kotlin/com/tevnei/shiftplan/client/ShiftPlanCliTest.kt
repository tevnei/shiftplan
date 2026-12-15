package com.tevnei.shiftplan.client

import com.github.ajalt.clikt.testing.test
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ShiftPlanCliTest : HttpTestFixture() {
    private val from = "2026-12-14T09:00:00Z"
    private val to = "2026-12-14T17:00:00Z"
    private val range = "--from $from --to $to"
    private val times = """"startsAt":"$from","endsAt":"$to""""
    private val week = "2026-12-14"

    private fun cli(command: String) = ShiftPlan().test("--server $url $command")

    private fun expect(command: String, response: String, status: Int = 200) {
        replies.add(status to response)
        val result = cli("--json $command")
        assertEquals(0, result.statusCode, result.output)
        if (response.isEmpty()) {
            assertTrue(result.output.contains(command.substringAfterLast(' ')))
        } else {
            assertEquals(Json.parseToJsonElement(response), Json.parseToJsonElement(result.output))
        }
    }

    @Test
    fun employeeCommands() {
        val fields = """"displayName":"Ava","roleIds":["cook","chef"],"maxWeeklyMinutes":600"""
        val employee = """{"id":"e","active":true,$fields}"""
        expect("employee create --name Ava --role cook --role chef --max-weekly-minutes 600", employee, 201)
        sent("POST /employees", "{$fields}")
        expect("employee list --active false --role chef", "[]")
        sent("GET /employees?active=false&roleId=chef")
        expect("employee get e", employee)
        sent("GET /employees/e")
        expect("employee update e --active false --clear-roles", employee)
        sent("PATCH /employees/e", """{"active":false,"roleIds":[]}""")
        expect("employee delete e", "", 204)
        sent("DELETE /employees/e")
    }

    @Test
    fun availabilityCommands() {
        val path = "/employees/e/availability"
        val response = """{"id":"a","employeeId":"e",$times}"""
        expect("availability create e $range", response, 201)
        sent("POST $path", "{$times}")
        expect("availability list e $range", "[$response]")
        sent("GET $path?from=$from&to=$to")
        expect("availability update e a --to $to", response)
        sent("PATCH $path/a", """{"endsAt":"$to"}""")
        expect("availability delete e a", "", 204)
        sent("DELETE $path/a")
    }

    @Test
    fun shiftCommands() {
        val fields = """"requiredRoleId":"chef",$times,"requiredHeadcount":2"""
        val shift = """{"id":"s",$fields}"""
        expect("shift create --role chef $range --headcount 2", shift, 201)
        sent("POST /shifts", "{$fields}")
        expect("shift list $range", "[$shift]")
        sent("GET /shifts?from=$from&to=$to")
        expect("shift get s", shift)
        sent("GET /shifts/s")
        expect("shift update s --headcount 2", shift)
        sent("PATCH /shifts/s", """{"requiredHeadcount":2}""")
        expect("shift delete s", "", 204)
        sent("DELETE /shifts/s")
    }

    @Test
    fun schedulingCommands() {
        val fields = """"shiftId":"s","employeeId":"e""""
        val assignment = """{"id":"a",$fields}"""
        expect("schedule recommend s --limit 3", """{"shiftId":"s","candidates":[]}""")
        sent("POST /scheduling/recommendations", """{"shiftId":"s","limit":3}""")
        expect("schedule confirm s e", assignment, 201)
        sent("POST /assignments", "{$fields}")
        expect("schedule list --week-start $week --employee e", "[$assignment]")
        sent("GET /assignments?weekStart=$week&employeeId=e")
        expect("schedule replace a b", assignment.replace("\"e\"", "\"b\""))
        sent("PATCH /assignments/a", """{"employeeId":"b"}""")
        expect("schedule cancel a", "", 204)
        sent("DELETE /assignments/a")
    }

    @Test
    fun reportCommands() {
        val fields = """"weekStart":"$week","timeZone":"UTC""""
        for (name in listOf("weekly-schedule", "weekly-hours", "unfilled-shifts")) {
            val key = if (name == "weekly-hours") "employees" else "shifts"
            expect("report $name --week-start $week", """{$fields,"$key":[]}""")
            sent("GET /reports/$name?weekStart=$week")
        }
    }

    @Test
    fun helpDoesNotContactServer() {
        val root = cli("--help")
        assertEquals(0, root.statusCode)
        for (name in listOf("employee", "availability", "shift", "schedule", "report")) {
            assertTrue(root.output.contains(name), root.output)
            assertEquals(0, cli("$name --help").statusCode)
        }
        assertTrue(cli("shift create --help").output.contains("--headcount"))
        assertTrue(calls.isEmpty())
    }

    @Test
    fun invalidArgumentsDoNotSendRequests() {
        val invalid = listOf(
            "employee update e --clear-roles --role cook",
            "employee update e",
            "shift update s --headcount many",
            "availability update e a --from 2026-12-14T09:00:01Z",
            "report weekly-hours --week-start yesterday",
            "schedule confirm s",
            "shift get ..",
            "availability list e --from badZ --to $to",
            "schedule recommend s --limit 101",
            "shift update s --headcount 0",
            "report weekly-hours --week-start 2026-12-15",
        )
        for (command in invalid) {
            assertEquals(1, cli(command).statusCode, command)
        }
        assertTrue(calls.isEmpty())
    }

    @Test
    fun rejectsInvalidServerUrls() {
        val invalid = listOf("ftp://localhost", "http://localhost:99999", "$url?query=value", "http://[", "http://a:0")
        for (address in invalid) {
            val result = ShiftPlan().test(listOf("--server", address, "employee", "list"))
            assertEquals(1, result.statusCode, address)
            assertTrue(result.output.contains("--server"), result.output)
        }
        assertTrue(calls.isEmpty())
    }

    @Test
    fun conflictShowsFieldAndReturnsFailure() {
        val detail = """{"field":"employeeId","message":"overlapping shift"}"""
        replies.add(409 to """{"code":"SCHEDULING_CONFLICT","message":"busy","details":[$detail]}""")
        val result = cli("schedule confirm s e")
        assertEquals(4, result.statusCode)
        assertTrue(result.output.contains("employeeId: overlapping shift"), result.output)
    }

    @Test
    fun bareCommandChecksHealth() {
        expect("", """{"status":"ok","service":"shiftplan-server"}""")
        assertEquals("GET /health", calls.remove().first)
    }
}
