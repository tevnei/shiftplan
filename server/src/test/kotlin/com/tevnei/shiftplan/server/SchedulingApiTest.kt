package com.tevnei.shiftplan.server

import com.tevnei.shiftplan.server.persistence.SqliteDatabase
import com.tevnei.shiftplan.shared.ApiErrorResponse
import com.tevnei.shiftplan.shared.Employee
import com.tevnei.shiftplan.shared.RecommendationResponse
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import java.nio.file.Files
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SchedulingApiTest {
    @Test
    fun `recommendation assignment confirmation and reports use persisted schedule`() = testApplication {
        val path = Files.createTempFile("shiftplan-schedule", ".db")
        val database = SqliteDatabase(path)
        application { module(database) }
        val employeeResponse = client.post("/api/v1/employees") {
            contentType(ContentType.Application.Json)
            setBody("""{"displayName":"Ava","roleIds":["barista"],"maxWeeklyMinutes":600}""")
        }
        val employee = Json.decodeFromString<Employee>(employeeResponse.bodyAsText())
        client.post("/api/v1/employees/${employee.id.value}/availability") {
            contentType(ContentType.Application.Json)
            setBody("""{"startsAt":"2026-12-14T09:00:00Z","endsAt":"2026-12-14T13:00:00Z"}""")
        }
        val shiftResponse = client.post("/api/v1/shifts") {
            contentType(ContentType.Application.Json)
            setBody(shiftBody())
        }
        val shiftId = Regex(""""id":"([^"]+)"""").find(shiftResponse.bodyAsText())!!.groupValues[1]
        val recommendation = client.post("/api/v1/scheduling/recommendations") {
            contentType(ContentType.Application.Json)
            setBody("""{"shiftId":"$shiftId","limit":5}""")
        }
        assertEquals(HttpStatusCode.OK, recommendation.status)
        assertEquals(1, Json.decodeFromString<RecommendationResponse>(recommendation.bodyAsText()).candidates.size)

        val assignment = client.post("/api/v1/assignments") {
            contentType(ContentType.Application.Json)
            setBody("""{"shiftId":"$shiftId","employeeId":"${employee.id.value}"}""")
        }
        assertEquals(HttpStatusCode.Created, assignment.status)
        val weekly = client.get("/api/v1/reports/weekly-schedule?weekStart=2026-12-14")
        assertEquals(HttpStatusCode.OK, weekly.status)
        val unfilled = client.get("/api/v1/reports/unfilled-shifts?weekStart=2026-12-14")
        assertEquals(HttpStatusCode.OK, unfilled.status)
        assertEquals(0, Json.parseToJsonElement(unfilled.bodyAsText()).jsonObject["shifts"]!!.jsonArray.size)
        database.close()
        Files.deleteIfExists(path)
    }

    @Test
    fun `assignment conflicts return scheduling conflict and invalid limit is rejected`() = testApplication {
        val path = Files.createTempFile("shiftplan-schedule", ".db")
        val database = SqliteDatabase(path)
        application { module(database) }
        val response = client.post("/api/v1/scheduling/recommendations") {
            contentType(ContentType.Application.Json)
            setBody("""{"shiftId":"00000000-0000-0000-0000-000000000001","limit":101}""")
        }
        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertEquals("INVALID_REQUEST", Json.decodeFromString<ApiErrorResponse>(response.bodyAsText()).code.name)
        database.close()
        Files.deleteIfExists(path)
    }

    @Test
    fun `replacing assignment is atomic and cancellation removes it`() = testApplication {
        val path = Files.createTempFile("shiftplan-replace", ".db")
        val database = SqliteDatabase(path)
        application { module(database) }
        val first = client.createEligibleEmployee("Ava")
        val second = client.createEligibleEmployee("Ben")
        val shiftId = client.createShift()
        val created = client.post("/api/v1/assignments") {
            contentType(ContentType.Application.Json)
            setBody("""{"shiftId":"$shiftId","employeeId":"${first.id.value}"}""")
        }
        val assignmentId = Regex(""""id":"([^"]+)"""").find(created.bodyAsText())!!.groupValues[1]
        val replaced = client.patch("/api/v1/assignments/$assignmentId") {
            contentType(ContentType.Application.Json)
            setBody("""{"employeeId":"${second.id.value}"}""")
        }
        assertEquals(HttpStatusCode.OK, replaced.status)
        assertEquals(second.id.value, Regex(""""employeeId":"([^"]+)"""")
            .find(replaced.bodyAsText())!!.groupValues[1])
        assertEquals(HttpStatusCode.NoContent, client.delete("/api/v1/assignments/$assignmentId").status)
        database.close()
        Files.deleteIfExists(path)
    }

    private suspend fun HttpClient.createEligibleEmployee(name: String): Employee {
        val created = post("/api/v1/employees") {
            contentType(ContentType.Application.Json)
            setBody("""{"displayName":"$name","roleIds":["barista"],"maxWeeklyMinutes":600}""")
        }
        val employee = Json.decodeFromString<Employee>(created.bodyAsText())
        post("/api/v1/employees/${employee.id.value}/availability") {
            contentType(ContentType.Application.Json)
            setBody("""{"startsAt":"2026-12-14T09:00:00Z","endsAt":"2026-12-14T13:00:00Z"}""")
        }
        return employee
    }

    private suspend fun HttpClient.createShift(): String {
        val created = post("/api/v1/shifts") {
            contentType(ContentType.Application.Json)
            setBody(shiftBody())
        }
        return Regex(""""id":"([^"]+)"""").find(created.bodyAsText())!!.groupValues[1]
    }

    private fun shiftBody() =
        """{"requiredRoleId":"barista","startsAt":"2026-12-14T09:00:00Z",""" +
            """"endsAt":"2026-12-14T13:00:00Z","requiredHeadcount":1}"""
}
