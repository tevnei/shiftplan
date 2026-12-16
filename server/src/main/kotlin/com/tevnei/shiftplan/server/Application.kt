package com.tevnei.shiftplan.server

import com.tevnei.shiftplan.domain.SchedulingEngine
import com.tevnei.shiftplan.server.api.ApiFailure
import com.tevnei.shiftplan.server.api.apiRoutes
import com.tevnei.shiftplan.server.api.invalidRequest
import com.tevnei.shiftplan.server.api.notFound
import com.tevnei.shiftplan.server.api.respondFailure
import com.tevnei.shiftplan.server.api.respondUnexpected
import com.tevnei.shiftplan.server.persistence.Repositories
import com.tevnei.shiftplan.server.persistence.SqliteDatabase
import com.tevnei.shiftplan.server.scheduling.ScheduleReportService
import com.tevnei.shiftplan.server.scheduling.SchedulingEditGuard
import com.tevnei.shiftplan.server.scheduling.SchedulingService
import com.tevnei.shiftplan.shared.HealthResponse
import com.tevnei.shiftplan.shared.ApiErrorCode
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.JsonConvertException
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import java.nio.file.Path

private const val DEFAULT_PORT = 8080
private const val MAX_PORT = 65535

internal fun serverPort(value: String?): Int {
    if (value == null) return DEFAULT_PORT
    return requireNotNull(value.toIntOrNull()?.takeIf { it in 1..MAX_PORT }) {
        "SHIFTPLAN_PORT must be an integer from 1 to 65535."
    }
}

fun main() {
    val port = serverPort(System.getenv("SHIFTPLAN_PORT"))
    embeddedServer(Netty, port = port, host = "0.0.0.0", module = { module() }).start(wait = true)
}

fun Application.module() {
    val databasePath = System.getenv("SHIFTPLAN_DATABASE")?.let(Path::of)
        ?: Path.of("shiftplan.db")
    val database = SqliteDatabase(databasePath)
    monitor.subscribe(ApplicationStopped) { database.close() }
    module(database)
}

fun Application.module(
    database: SqliteDatabase,
    zone: java.time.ZoneId = java.time.ZoneId.of(System.getenv("SHIFTPLAN_TIME_ZONE") ?: "UTC"),
) {
    val repositories = Repositories(database)
    val scheduling = SchedulingService(database, repositories, zone = zone)
    val reports = ScheduleReportService(repositories, zone)
    val editGuard = SchedulingEditGuard(database, repositories, SchedulingEngine(), zone)
    install(ContentNegotiation) {
        json(kotlinx.serialization.json.Json {
            isLenient = false
            ignoreUnknownKeys = false
            encodeDefaults = true
        })
    }
    install(StatusPages) {
        exception<ApiFailure> { call, failure -> call.respondFailure(failure) }
        exception<BadRequestException> { call, _ -> call.respondFailure(invalidRequest("Invalid request body.")) }
        exception<JsonConvertException> { call, _ ->
            call.respondFailure(invalidRequest("Malformed JSON request body."))
        }
        status(HttpStatusCode.NotFound) { call, _ -> call.respondFailure(notFound("Resource")) }
        status(HttpStatusCode.UnsupportedMediaType, HttpStatusCode.MethodNotAllowed) { call, status ->
            call.respondFailure(ApiFailure(status, ApiErrorCode.INVALID_REQUEST, status.description))
        }
        exception<Throwable> { call, error -> call.respondUnexpected(error) }
    }
    routing {
        get("/health") { call.respond(HealthResponse("ok", "shiftplan-server")) }
        apiRoutes(repositories, scheduling, reports, editGuard)
    }
}
