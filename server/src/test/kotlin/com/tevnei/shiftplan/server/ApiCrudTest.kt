package com.tevnei.shiftplan.server

import com.tevnei.shiftplan.server.persistence.SqliteDatabase
import com.tevnei.shiftplan.server.api.mapPersistenceFailure
import com.tevnei.shiftplan.shared.ApiErrorCode
import com.tevnei.shiftplan.shared.ApiErrorResponse
import com.tevnei.shiftplan.shared.Employee
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import java.nio.file.Files
import java.sql.SQLException
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class ApiCrudTest {
    @Test
    fun `only constraint conflicts map to resource in use and storage messages stay private`() {
        for (message in listOf("foreign key constraint failed", "UNIQUE constraint failed")) {
            val error = mapPersistenceFailure(SQLException(message), "Employee")
            assertEquals(HttpStatusCode.Conflict, error.status)
            assertEquals(ApiErrorCode.RESOURCE_IN_USE, error.code)
            assertEquals("Employee is referenced by another resource.", error.message)
        }
        for (exception in listOf(SQLException(), SQLException("private database path"))) {
            val error = mapPersistenceFailure(exception, "Employee")
            assertEquals(HttpStatusCode.InternalServerError, error.status)
            assertEquals(ApiErrorCode.INTERNAL_ERROR, error.code)
            assertEquals("An unexpected server error occurred.", error.message)
        }
    }

    @Test
    fun `employee create list patch and delete follow contract`() = testApplication {
        val path = Files.createTempFile("shiftplan-api", ".db")
        val database = SqliteDatabase(path)
        application { module(database) }

        val created = client.post("/api/v1/employees") {
            contentType(ContentType.Application.Json)
            setBody("""{"displayName":"Ava Chen","roleIds":["barista"],"maxWeeklyMinutes":1200}""")
        }
        assertEquals(HttpStatusCode.Created, created.status)
        val employee = Json.decodeFromString<Employee>(created.bodyAsText())

        val listed = client.get("/api/v1/employees?active=true&roleId=barista")
        assertEquals(HttpStatusCode.OK, listed.status)
        assertEquals(listOf(employee), Json.decodeFromString<List<Employee>>(listed.bodyAsText()))

        val patched = client.patch("/api/v1/employees/${employee.id.value}") {
            contentType(ContentType.Application.Json)
            setBody("""{"active":false}""")
        }
        assertEquals(HttpStatusCode.OK, patched.status)
        assertFalse(Json.decodeFromString<Employee>(patched.bodyAsText()).active)

        val deleted = client.delete("/api/v1/employees/${employee.id.value}")
        assertEquals(HttpStatusCode.NoContent, deleted.status)
        database.close()
        Files.deleteIfExists(path)
    }

    @Test
    fun `invalid body malformed path and missing resource use common error shape`() = testApplication {
        val path = Files.createTempFile("shiftplan-api", ".db")
        val database = SqliteDatabase(path)
        application { module(database) }

        val invalidBody = client.post("/api/v1/employees") {
            contentType(ContentType.Application.Json)
            setBody("""{"displayName":" ","roleIds":["bad role"],"maxWeeklyMinutes":2500}""")
        }
        assertEquals(HttpStatusCode.BadRequest, invalidBody.status)
        assertEquals("INVALID_REQUEST", Json.decodeFromString<ApiErrorResponse>(invalidBody.bodyAsText()).code.name)

        val malformedPath = client.get("/api/v1/employees/not-a-uuid")
        assertEquals(HttpStatusCode.BadRequest, malformedPath.status)
        assertEquals("INVALID_REQUEST", Json.decodeFromString<ApiErrorResponse>(malformedPath.bodyAsText()).code.name)

        val missing = client.get("/api/v1/employees/00000000-0000-0000-0000-000000000001")
        assertEquals(HttpStatusCode.NotFound, missing.status)
        assertEquals("RESOURCE_NOT_FOUND", Json.decodeFromString<ApiErrorResponse>(missing.bodyAsText()).code.name)
        database.close()
        Files.deleteIfExists(path)
    }

    @Test
    fun `malformed JSON returns invalid request`() = testApplication {
        val path = Files.createTempFile("shiftplan-api", ".db")
        val database = SqliteDatabase(path)
        application { module(database) }
        val response = client.post("/api/v1/shifts") {
            contentType(ContentType.Application.Json)
            setBody("{broken")
        }
        assertEquals(HttpStatusCode.BadRequest, response.status)
        val error = Json.decodeFromString<ApiErrorResponse>(response.bodyAsText())
        assertEquals("INVALID_REQUEST", error.code.name)
        assertEquals(emptyList<String>(), error.details.filter { it.message.isBlank() })
        database.close()
        Files.deleteIfExists(path)
    }
}
