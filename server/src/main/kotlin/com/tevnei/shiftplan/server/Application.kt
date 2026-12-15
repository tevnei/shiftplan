package com.tevnei.shiftplan.server

import com.tevnei.shiftplan.domain.SchedulingEngine
import com.tevnei.shiftplan.server.api.ApiFailure
import com.tevnei.shiftplan.server.api.apiRoutes
import com.tevnei.shiftplan.server.api.invalidBody
import com.tevnei.shiftplan.server.api.invalidJsonBody
import com.tevnei.shiftplan.server.api.respondFailure
import com.tevnei.shiftplan.server.api.respondUnexpected
import com.tevnei.shiftplan.server.persistence.Repositories
import com.tevnei.shiftplan.server.persistence.SqliteDatabase
import com.tevnei.shiftplan.server.scheduling.ScheduleReportService
import com.tevnei.shiftplan.server.scheduling.SchedulingEditGuard
import com.tevnei.shiftplan.server.scheduling.SchedulingService
import com.tevnei.shiftplan.shared.HealthResponse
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

fun main() {
    val port = System.getenv("SHIFTPLAN_PORT")?.toIntOrNull() ?: DEFAULT_PORT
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
    install(ContentNegotiation) { json() }
    install(StatusPages) {
        exception<ApiFailure> { call, failure -> call.respondFailure(failure) }
        exception<BadRequestException> { call, failure -> call.respondFailure(invalidBody(failure)) }
        exception<JsonConvertException> { call, failure -> call.respondFailure(invalidJsonBody(failure)) }
        exception<Throwable> { call, _ -> call.respondUnexpected() }
    }
    routing {
        get("/health") { call.respond(HealthResponse("ok", "shiftplan-server")) }
        apiRoutes(repositories, scheduling, reports, editGuard)
    }
}
