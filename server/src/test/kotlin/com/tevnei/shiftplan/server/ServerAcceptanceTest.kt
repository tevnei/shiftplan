package com.tevnei.shiftplan.server

import com.tevnei.shiftplan.server.persistence.SqliteDatabase
import com.tevnei.shiftplan.shared.ApiErrorResponse
import com.tevnei.shiftplan.shared.Assignment
import com.tevnei.shiftplan.shared.Availability
import com.tevnei.shiftplan.shared.Employee
import com.tevnei.shiftplan.shared.EmployeeId
import com.tevnei.shiftplan.shared.HealthResponse
import com.tevnei.shiftplan.shared.RecommendationResponse
import com.tevnei.shiftplan.shared.Shift
import com.tevnei.shiftplan.shared.UnfilledShiftsResponse
import com.tevnei.shiftplan.shared.WeeklyHoursResponse
import com.tevnei.shiftplan.shared.WeeklyScheduleResponse
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import io.ktor.server.request.ApplicationReceivePipeline
import io.ktor.server.response.ApplicationSendPipeline
import kotlinx.coroutines.delay
import java.nio.file.Path
import java.time.ZoneId
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

private const val STAFF = "/api/v1/employees"
private const val SHIFTS = "/api/v1/shifts"
private const val JOBS = "/api/v1/assignments"
private const val ABSENT = "00000000-0000-0000-0000-000000000000"
private const val REPORTS = "/api/v1/reports"
private const val WEEK = "?weekStart=2099-01-05"
private const val WINDOW = """"startsAt":"2099-01-05T09:00:00Z","endsAt":"2099-01-05T10:00:00Z""""
private const val RANGE = "?from=2099-01-05T09:00:00Z&to=2099-01-05T10:00:00Z"
private const val SHIFT = """{$WINDOW,"requiredRoleId":"cook","requiredHeadcount":1}"""

class ServerAcceptanceTest {
    @TempDir
    lateinit var directory: Path

    @Test
    fun `only an absent port defaults to 8080`() {
        assertEquals(8080, serverPort(null))
        assertEquals(65535, serverPort("65535"))
        listOf("", "wrong", "0", "-1", "65536").forEach { value ->
            assertThrows(IllegalArgumentException::class.java) { serverPort(value) }
        }
    }

    @Test
    fun `routing and media errors have structured bodies and hide server types`() = scenario {
        get("/api/v1/unknown").failure(HttpStatusCode.NotFound, "RESOURCE_NOT_FOUND")
        put(STAFF).failure(HttpStatusCode.MethodNotAllowed, "INVALID_REQUEST")
        post(STAFF) { setBody("plain text") }.failure(HttpStatusCode.UnsupportedMediaType, "INVALID_REQUEST")
        val error = send(SHIFTS, "{broken").decode<ApiErrorResponse>(HttpStatusCode.BadRequest)
        assertEquals(false, error.details.any { it.message.contains("com.tevnei") })
    }

    @Test
    fun `invalid filters ranges and week formats are rejected`() = scenario {
        val employee = worker("A")
        val paths = listOf(
            "$SHIFTS?from=9999-12-31T00:00:00Z&to=%2B10000-01-01T00:00:00Z",
            "$STAFF?active=no", "$STAFF?roleId=Cook", SHIFTS, "$SHIFTS?from=bad&to=bad",
            "$SHIFTS${RANGE.replace("10:", "09:")}", "$STAFF/$employee/availability${RANGE.replace("10:", "09:")}",
            JOBS, "$JOBS?weekStart=bad", "$JOBS?weekStart=-0001-01-01", "$JOBS?weekStart=%2B10000-01-01",
            "$JOBS$WEEK&employeeId=bad",
        )
        paths.forEach { get(it).invalid() }
        assertEquals(emptyList<Employee>(), get("$STAFF?active=false").decode<List<Employee>>())
        assertEquals(emptyList<Employee>(), get("$STAFF?roleId=baker").decode<List<Employee>>())
        assertEquals(employee, get(STAFF).decode<List<Employee>>().single().id.value)
    }

    @Test
    fun `empty patches and invalid field boundaries cannot change stored resources`() = scenario {
        val worker = worker("A")
        val path = "$STAFF/$worker"
        val base = "$path/availability"
        val window = get("$base$RANGE").decode<List<Availability>>().single()
        val shift = create<Shift>(SHIFTS, SHIFT)
        val resource = "$SHIFTS/${shift.id.value}"
        for (patch in listOf("{}", """{"maxWeeklyMinutes":0}""", """{"maxWeeklyMinutes":2401}""",
            """{"roleIds":["Bad"]}""")) {
            edit(path, patch).invalid()
        }
        edit(resource, "{}").invalid()
        edit(resource, """{"requiredHeadcount":0}""").invalid()
        val interval = "$base/${window.id.value}"
        edit(interval, "{}").invalid()
        edit(interval, """{"endsAt":"2099-01-05T09:00:00Z"}""").invalid()
        assertEquals(window, edit(interval, "{$WINDOW}").decode<Availability>())
        assertEquals(shift, get(resource).decode<Shift>())
        assertEquals("A", get(path).decode<Employee>().displayName)
    }

    @Test
    fun `missing resources cannot be edited deleted or assigned`() = scenario {
        val a = worker("A")
        val s = create<Shift>(SHIFTS, SHIFT).id.value
        val path = "$STAFF/$ABSENT"
        val base = "$STAFF/$a/availability"
        listOf(
            get("$SHIFTS/$ABSENT"), get("$path/availability$RANGE"), send("$path/availability", "{$WINDOW}"),
            edit(path, """{"active":false}"""), edit("$base/$ABSENT", "{$WINDOW}"), delete("$base/$ABSENT"),
            edit("$SHIFTS/$ABSENT", SHIFT), delete(path), delete("$SHIFTS/$ABSENT"),
            send("/api/v1/scheduling/recommendations", """{"shiftId":"$ABSENT"}"""),
            send(JOBS, job(ABSENT, a)), send(JOBS, job(s, ABSENT)),
            edit("$JOBS/$ABSENT", """{"employeeId":"$a"}"""),
        ).forEach { it.failure(HttpStatusCode.NotFound, "RESOURCE_NOT_FOUND") }
        val original = create<Assignment>(JOBS, job(s, a))
        edit("$JOBS/${original.id.value}", """{"employeeId":"$ABSENT"}""")
            .failure(HttpStatusCode.NotFound, "RESOURCE_NOT_FOUND")
        assertEquals(listOf(original), get("$JOBS$WEEK").decode<List<Assignment>>())
    }

    @Test
    fun `next Monday is exclusive and replacement transfers only the current week`() = scenario {
        val a = worker("A")
        val b = worker("B")
        val current = create<Shift>(SHIFTS, SHIFT)
        val nextWindow = WINDOW.replace("05T09", "11T16").replace("05T10", "11T17")
        val next = create<Shift>(SHIFTS, SHIFT.replace(WINDOW, nextWindow))
        create<Availability>("$STAFF/$a/availability", "{$nextWindow}")
        val future = create<Assignment>(JOBS, job(next.id.value, a))
        val original = create<Assignment>(JOBS, job(current.id.value, a))
        val path = "$JOBS/${original.id.value}"
        val changed = edit(path, """{"employeeId":"$b"}""").decode<Assignment>()
        assertEquals(original.copy(employeeId = EmployeeId(b)), changed)
        assertEquals(listOf(changed), get("$JOBS$WEEK").decode<List<Assignment>>())
        assertEquals(listOf(future), get("$JOBS?weekStart=2099-01-12").decode<List<Assignment>>())
        val schedule = get("$REPORTS/weekly-schedule$WEEK").decode<WeeklyScheduleResponse>()
        assertEquals(current, schedule.shifts.single().shift)
        val hours = get("$REPORTS/weekly-hours$WEEK").decode<WeeklyHoursResponse>().employees
        assertEquals(mapOf(a to 0, b to 60), hours.associate { it.employeeId.value to it.assignedMinutes })
        assertEquals(0, get("$REPORTS/unfilled-shifts$WEEK").decode<UnfilledShiftsResponse>().shifts.size)
        send("/api/v1/scheduling/recommendations", """{"shiftId":"${current.id.value}","limit":101}""").invalid()
    }

    @Test
    fun `availability patch respects ownership and omitted start before deleting employee`() = scenario {
        val a = worker("A")
        val b = worker("B")
        val path = "$STAFF/$a/availability"
        val original = get("$path$RANGE").decode<List<Availability>>().single()
        val id = original.id.value
        val patch = """{"endsAt":"2099-01-05T11:00:00Z"}"""
        edit("$STAFF/$b/availability/$id", patch).failure(HttpStatusCode.NotFound, "RESOURCE_NOT_FOUND")
        val updated = edit("$path/$id", patch).decode<Availability>()
        assertEquals(original.startsAt, updated.startsAt)
        assertEquals("2099-01-05T11:00:00Z", updated.endsAt.toString())
        assertEquals(HttpStatusCode.NoContent, delete("$STAFF/$a").status)
        get("$path$RANGE").failure(HttpStatusCode.NotFound, "RESOURCE_NOT_FOUND")
    }

    @Test
    fun `reports isolate weeks workers and vacancies after edits`() = scenario {
        val a = worker("A")
        val b = worker("B")
        val shift = create<Shift>(SHIFTS, SHIFT)
        val old = create<Shift>(SHIFTS, SHIFT.replace("2099", "2019"))
        val base = "$STAFF/$a/availability"
        val window = create<Availability>(base, "{${WINDOW.replace("2099", "2019")}}")
        create<Assignment>(JOBS, job(old.id.value, a))
        val current = create<Assignment>(JOBS, job(shift.id.value, a))
        assertEquals(HttpStatusCode.NoContent, delete("$base/${window.id.value}").status)
        val change = """{"requiredHeadcount":2}"""
        val path = "$SHIFTS/${shift.id.value}"
        assertEquals(2, edit(path, change).decode<Shift>().requiredHeadcount)
        create<Assignment>(JOBS, job(shift.id.value, b))
        assertEquals(listOf(current), get("$JOBS$WEEK&employeeId=$a").decode<List<Assignment>>())
        assertEquals(1, get("$REPORTS/weekly-schedule$WEEK").decode<WeeklyScheduleResponse>().shifts.size)
        assertEquals(0, get("$REPORTS/unfilled-shifts$WEEK").decode<UnfilledShiftsResponse>().shifts.size)
        edit("$STAFF/$b", """{"active":false}""").decode<Employee>()
        val hours = get("$REPORTS/weekly-hours$WEEK").decode<WeeklyHoursResponse>().employees.single()
        assertEquals(a, hours.employeeId.value)
        assertEquals(60, hours.assignedMinutes)
    }

    private fun scenario(block: suspend HttpClient.() -> Unit) {
        SqliteDatabase(directory.resolve("test.db")).use { db ->
            testApplication {
                application {
                    module(db, ZoneId.of("Asia/Shanghai"))
                    // Exercise asynchronous body delivery and response backpressure in the test host.
                    receivePipeline.intercept(ApplicationReceivePipeline.Before) { delay(1) }
                    sendPipeline.intercept(ApplicationSendPipeline.Before) { delay(1) }
                }
                client.block()
            }
        }
    }

    @Test
    fun `health and availability filtering survive asynchronous delivery`() = scenario {
        assertEquals("ok", get("/health").decode<HealthResponse>().status)
        val path = "$STAFF/${worker("A")}/availability"
        val later = WINDOW.replace("10:", "11:").replace("09:", "10:")
        val earlier = WINDOW.replace("09:", "08:").replace("10:", "09:")
        create<Availability>(path, "{$later}")
        create<Availability>(path, "{$earlier}")
        val match = get("$path$RANGE").decode<List<Availability>>().single()
        assertEquals("2099-01-05T09:00:00Z", match.startsAt.toString())
    }

    @Test
    fun `confirmation survives restart and failed replacement then cancellation restores vacancy`() {
        scenario {
            val a = worker("A")
            val b = worker("B")
            val id = create<Shift>(SHIFTS, SHIFT).id.value
            val request = """{"shiftId":"$id","limit":2}"""
            val candidates = send("/api/v1/scheduling/recommendations", request)
                .decode<RecommendationResponse>().candidates
            assertEquals(listOf(a, b).sorted(), candidates.map { it.employeeId.value })
            assertEquals(emptyList<Assignment>(), get("$JOBS$WEEK").decode<List<Assignment>>())
            create<Assignment>(JOBS, job(id, a))
            send(JOBS, job(id, b)).conflict()
            edit("$STAFF/$b", """{"active":false}""").decode<Employee>()
        }
        scenario {
            val schedule = get("$REPORTS/weekly-schedule$WEEK").decode<WeeklyScheduleResponse>()
            assertEquals("Asia/Shanghai", schedule.timeZone)
            val original = schedule.shifts.single().assignments.single()
            val path = "$JOBS/${original.id.value}"
            val other = get("$STAFF?active=false").decode<List<Employee>>().single().id.value
            edit(path, """{"employeeId":"$other"}""").conflict()
            val filter = "&employeeId=${original.employeeId.value}"
            assertEquals(listOf(original), get("$JOBS$WEEK$filter").decode<List<Assignment>>())
            edit("$STAFF/$other", """{"active":true}""").decode<Employee>()
            val hours = get("$REPORTS/weekly-hours$WEEK").decode<WeeklyHoursResponse>()
            assertEquals(listOf(0, 60), hours.employees.map { it.assignedMinutes }.sorted())
            assertEquals(HttpStatusCode.NoContent, delete(path).status)
            delete(path).failure(HttpStatusCode.NotFound, "RESOURCE_NOT_FOUND")
            val gaps = get("$REPORTS/unfilled-shifts$WEEK").decode<UnfilledShiftsResponse>()
            assertEquals(1, gaps.shifts.single().unfilledHeadcount)
        }
    }

    @Test
    fun `future assignments protect resources while deactivation preserves existing places`() = scenario {
        val a = worker("A")
        val b = worker("B")
        val shift = create<Shift>(SHIFTS, SHIFT.replace(":1}", ":2}"))
        val id = shift.id.value
        create<Assignment>(JOBS, job(id, a))
        create<Assignment>(JOBS, job(id, b))
        delete("$STAFF/$a").failure(HttpStatusCode.Conflict, "RESOURCE_IN_USE")
        delete("$SHIFTS/$id").failure(HttpStatusCode.Conflict, "RESOURCE_IN_USE")
        edit("$STAFF/$a", """{"roleIds":[]}""").conflict()
        edit("$STAFF/$a", """{"maxWeeklyMinutes":59}""").conflict()
        edit("$SHIFTS/$id", """{"requiredHeadcount":1}""").conflict()
        edit("$SHIFTS/$id", """{"requiredRoleId":"chef"}""").conflict()
        edit("$SHIFTS/$id", """{"startsAt":"2000-01-01T00:00:00Z","endsAt":"2000-01-01T01:00:00Z"}""").conflict()
        assertEquals(shift, get("$SHIFTS/$id").decode<Shift>())
        val base = "$STAFF/$a/availability"
        val available = get("$base$RANGE").decode<List<Availability>>().single()
        val path = "$base/${available.id.value}"
        edit(path, """{"startsAt":"2099-01-05T09:01:00Z"}""").conflict()
        delete(path).conflict()
        edit("$STAFF/$a", """{"active":false}""").decode<Employee>()
        edit(path, """{"startsAt":"2099-01-05T08:00:00Z"}""").decode<Availability>()
        create<Availability>(base, "{$WINDOW}")
        assertEquals(HttpStatusCode.NoContent, delete(path).status)
        assertEquals(2, get("$JOBS$WEEK").decode<List<Assignment>>().size)
    }

    @Test
    fun `concurrent claims on overlapping shifts cannot double book one worker`() = scenario {
        val employee = worker("A")
        val shifts = List(2) { create<Shift>(SHIFTS, SHIFT).id.value }
        val results = coroutineScope {
            shifts.map { async { send(JOBS, job(it, employee)) } }.awaitAll()
        }
        results.single { it.status == HttpStatusCode.Conflict }.conflict()
        val winner = results.single { it.status == HttpStatusCode.Created }.decode<Assignment>(HttpStatusCode.Created)
        assertEquals(listOf(winner), get("$JOBS$WEEK").decode<List<Assignment>>())
    }

    @Test
    fun `concurrent confirmations cannot overfill or double book`() = scenario {
        val a = worker("A")
        val b = worker("B")
        val id = create<Shift>(SHIFTS, SHIFT).id.value
        val results = coroutineScope {
            listOf(a, b).map { async { send(JOBS, job(id, it)) } }.awaitAll()
        }
        results.single { it.status == HttpStatusCode.Conflict }.conflict()
        val winner = results.single { it.status == HttpStatusCode.Created }.decode<Assignment>(HttpStatusCode.Created)
        val overlap = create<Shift>(SHIFTS, SHIFT).id.value
        send(JOBS, job(overlap, winner.employeeId.value)).conflict()
        assertEquals(listOf(winner), get("$JOBS$WEEK").decode<List<Assignment>>())
    }

    @Test
    fun `local week permits exact Monday end and rejects later end on create and patch`() = scenario {
        val boundary = SHIFT.replace("05T09", "11T15").replace("05T10", "11T16")
        val invalid = boundary.replace("16:00", "16:01")
        send(SHIFTS, invalid).conflict()
        val shift = create<Shift>(SHIFTS, boundary)
        val path = "$SHIFTS/${shift.id.value}"
        edit(path, invalid).conflict()
        val updated = edit(path, """{"requiredHeadcount":2,"startsAt":null}""").decode<Shift>()
        assertEquals(shift.copy(requiredHeadcount = 2), updated)
        assertEquals(emptyList<Shift>(), get("$SHIFTS$RANGE").decode<List<Shift>>())
        assertEquals(HttpStatusCode.NoContent, delete(path).status)
    }

    @Test
    fun `SQLite failure after replacement rolls back and hides database details`() {
        SqliteDatabase(directory.resolve("test.db")).use { db ->
            db.transaction { connection ->
                connection.createStatement().use {
                    it.execute(
                        """CREATE TRIGGER reject_change AFTER UPDATE ON assignments
                            BEGIN SELECT RAISE(FAIL, 'private trigger message'); END""",
                    )
                }
            }
        }
        scenario {
            val a = worker("A")
            val b = worker("B")
            val shift = create<Shift>(SHIFTS, SHIFT)
            val original = create<Assignment>(JOBS, job(shift.id.value, a))
            val response = edit("$JOBS/${original.id.value}", """{"employeeId":"$b"}""")
            val error = response.decode<ApiErrorResponse>(HttpStatusCode.InternalServerError)
            assertEquals("INTERNAL_ERROR", error.code.name)
            assertEquals("An unexpected server error occurred.", error.message)
            assertEquals(0, error.details.size)
            assertEquals(listOf(original), get("$JOBS$WEEK").decode<List<Assignment>>())
            assertEquals(HttpStatusCode.NoContent, delete("$JOBS/${original.id.value}").status)
        }
    }

    @Test
    fun `concurrent partial updates preserve unrelated fields and availability ownership`() = scenario {
        val path = "$STAFF/${worker("A")}"
        val other = "$STAFF/${worker("B")}"
        val availability = get("$path/availability$RANGE").decode<List<Availability>>().single()
        delete("$other/availability/${availability.id.value}").failure(HttpStatusCode.NotFound, "RESOURCE_NOT_FOUND")
        coroutineScope {
            listOf("""{"roleIds":[]}""", """{"displayName":"New"}""").map {
                async { edit(path, it).decode<Employee>() }
            }.awaitAll()
        }
        val updated = get(path).decode<Employee>()
        assertEquals("New", updated.displayName)
        assertEquals(emptySet<String>(), updated.roleIds)
    }

    @Test
    fun `ended confirmations lock shift and reported hours`() = scenario {
        val a = worker("A")
        val b = worker("B")
        for (id in listOf(a, b)) {
            create<Availability>("$STAFF/$id/availability", "{${WINDOW.replace("2099", "2019")}}")
        }
        val old = create<Shift>(SHIFTS, SHIFT.replace("2099", "2019").replace(":1}", ":2}"))
        val id = old.id.value
        val confirmed = create<Assignment>(JOBS, job(id, a))
        val path = "$JOBS/${confirmed.id.value}"
        edit("$SHIFTS/$id", """{"requiredRoleId":"pilot","endsAt":"2019-01-05T21:00:00Z"}""").conflict()
        edit(path, """{"employeeId":"$b"}""").conflict()
        delete(path).conflict()
        send(JOBS, job(id, b)).conflict()
        edit("$STAFF/$a", """{"active":false}""").decode<Employee>()
        edit("$SHIFTS/$id", "{$WINDOW}").conflict()
        assertEquals(old, get("$SHIFTS/$id").decode<Shift>())
        assertEquals(emptyList<Assignment>(), get("$JOBS$WEEK").decode<List<Assignment>>())
        val hours = get("$REPORTS/weekly-hours?weekStart=2018-12-31").decode<WeeklyHoursResponse>()
        assertEquals(60, hours.employees.single { it.employeeId.value == a }.assignedMinutes)
    }

    @Test
    fun `inactive worker cannot be retimed within availability`() = scenario {
        val a = worker("A")
        val id = create<Shift>(SHIFTS, SHIFT).id.value
        create<Assignment>(JOBS, job(id, a))
        edit("$STAFF/$a", """{"active":false}""").decode<Employee>()
        edit("$SHIFTS/$id", """{"startsAt":"2099-01-05T09:15:00Z"}""").conflict()
        edit("$SHIFTS/$id", """{"requiredHeadcount":2}""").decode<Shift>()
    }

    @Test
    fun `malformed and out of contract bodies never persist`() = scenario {
        val valid = """{"displayName":"Ava","roleIds":["cook"],"maxWeeklyMinutes":60}"""
        listOf(
            valid.replace("\"displayName\"", "displayName"),
            valid.replace("\"Ava\"", "Ava"),
            valid.replace("}", ""","extra":1}"""),
            valid.replace("}", ",}"),
            "{}",
        ).forEach { send(STAFF, it).invalid() }
        assertEquals(emptyList<Employee>(), get(STAFF).decode<List<Employee>>())
        for (date in listOf("+10000-01-05", "-0001-01-05", "2099-02-29")) {
            send(SHIFTS, SHIFT.replace("2099-01-05", date)).invalid()
        }
    }

    @Test
    fun `invalid inputs use the shared error envelope`() = scenario {
        listOf(
            get("$JOBS$WEEK&employeeId=1-2-3-4-5"),
            get("$REPORTS/weekly-hours?weekStart=2099-01-06"),
            get("$SHIFTS?from=bad"),
            get("$STAFF?active=maybe"),
            send(SHIFTS, SHIFT.replace("09:00:00Z", "09:00:01Z")),
            send(SHIFTS, SHIFT.replace("Z", "+08:00")),
            send(JOBS, job("bad", "bad")),
            edit("$STAFF/${worker("A")}", "{}"),
        ).forEach { it.failure(HttpStatusCode.BadRequest, "INVALID_REQUEST") }
    }
}

private fun job(id: String, employee: String) = """{"shiftId":"$id","employeeId":"$employee"}"""

private suspend fun HttpClient.worker(name: String): String {
    val body = """{"displayName":"$name","roleIds":["cook"],"maxWeeklyMinutes":120}"""
    val id = create<Employee>(STAFF, body).id.value
    create<Availability>("$STAFF/$id/availability", "{$WINDOW}")
    return id
}

private suspend inline fun <reified T> HttpClient.create(path: String, body: String): T =
    send(path, body).decode(HttpStatusCode.Created)

private suspend fun HttpClient.send(path: String, body: String) = post(path) {
    contentType(ContentType.Application.Json)
    setBody(body)
}

private suspend fun HttpClient.edit(path: String, body: String) = patch(path) {
    contentType(ContentType.Application.Json)
    setBody(body)
}

private suspend inline fun <reified T> HttpResponse.decode(expected: HttpStatusCode = HttpStatusCode.OK): T {
    val body = bodyAsText()
    assertEquals(expected, status, body)
    return Json.decodeFromString(body)
}

private suspend fun HttpResponse.conflict() = failure(HttpStatusCode.Conflict, "SCHEDULING_CONFLICT")

private suspend fun HttpResponse.invalid() = failure(HttpStatusCode.BadRequest, "INVALID_REQUEST")

private suspend fun HttpResponse.failure(expected: HttpStatusCode, code: String) {
    assertEquals(code, decode<ApiErrorResponse>(expected).code.name)
}
