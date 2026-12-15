package com.tevnei.shiftplan.client

import com.github.ajalt.clikt.testing.test
import com.tevnei.shiftplan.shared.Employee
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TerminalOutputTest : HttpTestFixture() {
    private val week = "--week-start 2026-12-14"
    private val report = """"weekStart":"2026-12-14","timeZone":"Asia/Shanghai""""
    private val times = """"startsAt":"2026-12-14T22:00:00Z","endsAt":"2026-12-15T02:00:00Z""""
    private val shift = """{"id":"s","requiredRoleId":"cook",$times,"requiredHeadcount":2}"""
    private val assignment = """{"id":"a","employeeId":"e","shiftId":"s"}"""

    private fun runCommand(command: String) = ShiftPlan().test("--server $url $command")

    private fun success(command: String, reply: String, status: Int = 200): String {
        replies.add(status to reply)
        val result = runCommand(command)
        assertEquals(0, result.statusCode, result.output)
        assertEquals("", result.stderr)
        return result.stdout
    }

    private fun containsAll(output: String, vararg expected: String) {
        expected.forEach { assertTrue(output.contains(it), "Missing $it in $output") }
    }

    @Test
    fun employeesShowRolesAndCapWithoutTerminalControls() {
        val fields = """"id":"e","displayName":"周\n宇\u001b","active":false"""
        val response = """[{$fields,"roleIds":["cook"],"maxWeeklyMinutes":615}]"""
        val text = success("employee list", response)
        containsAll(text, "Employees (1)", "Employee ID", "周 宇", "Inactive", "cook", "10h 15m")
        assertFalse(text.contains('\u001b'))
    }

    @Test
    fun recommendationsPreserveServerOrder() {
        val first = """{"employeeId":"employee-z","assignedMinutesInWeek":30,"rank":1}"""
        val second = """{"employeeId":"employee-a","assignedMinutesInWeek":90,"rank":2}"""
        val body = """{"shiftId":"s","candidates":[$first,$second]}"""
        val text = success("schedule recommend s", body)
        containsAll(text, "Rank", "employee-z", "employee-a", "0h 30m", "1h 30m")
        assertTrue(text.indexOf("employee-z") < text.indexOf("employee-a"))
    }

    @Test
    fun scheduleShowsBothDatesAndCoverage() {
        val body = """{$report,"shifts":[{"shift":$shift,"assignments":[$assignment]}]}"""
        val text = success("report weekly-schedule $week", body)
        containsAll(text, "Asia/Shanghai", "UTC", "2026-12-14 22:00", "2026-12-15 02:00", "cook", "1/2")
    }

    @Test
    fun reportsSummarizeMinutesAndOpenPlaces() {
        val hours = """[{"employeeId":"A","assignedMinutes":61},{"employeeId":"B","assignedMinutes":59}]"""
        val text = success("report weekly-hours $week", """{$report,"employees":$hours}""")
        containsAll(text, "Total 2h 0m", "1h 1m", "0h 59m", "Minutes")
        val open = """{"shiftId":"s","requiredRoleId":"cook",$times,"unfilledHeadcount":2}"""
        val gaps = success("report unfilled-shifts $week", """{$report,"shifts":[$open]}""")
        containsAll(gaps, "Open places: 2", "cook", "UTC")
    }

    @Test
    fun emptyResultsAreSuccessful() {
        containsAll(success("employee list", "[]"), "No results")
        val empty = """{"shiftId":"s","candidates":[]}"""
        containsAll(success("schedule recommend s", empty), "No eligible employees")
    }

    @Test
    fun writesAcknowledgeResourceId() {
        containsAll(success("schedule confirm s e", assignment, 201), "OK  Confirmed assignment a")
        containsAll(success("schedule cancel a", "", 204), "OK  Cancelled assignment a")
    }

    @Test
    fun httpFailuresUseStderrAndDistinctExitCodes() {
        val codes = mapOf(400 to 1, 404 to 3, 409 to 4, 500 to 6, 502 to 6, 200 to 6)
        for ((status, code) in codes) {
            replies.add(status to "<html>unexpected payload</html>")
            val result = runCommand("employee list")
            assertEquals(code, result.statusCode)
            assertEquals("", result.stdout)
            containsAll(result.stderr, status.toString())
            assertFalse(result.stderr.contains("payload"))
        }
    }

    @Test
    fun connectionRefusedSuggestsServerOption() {
        server.stop(0)
        val result = runCommand("employee list")
        assertEquals(5, result.statusCode)
        assertEquals("", result.stdout)
        containsAll(result.stderr, "--server")
    }
}
