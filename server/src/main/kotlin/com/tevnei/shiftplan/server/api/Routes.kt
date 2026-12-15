package com.tevnei.shiftplan.server.api

import com.tevnei.shiftplan.server.persistence.Repositories
import com.tevnei.shiftplan.server.scheduling.ScheduleReportService
import com.tevnei.shiftplan.server.scheduling.SchedulingEditGuard
import com.tevnei.shiftplan.server.scheduling.SchedulingService
import io.ktor.server.routing.Route
import io.ktor.server.routing.route

internal fun Route.apiRoutes(
    repositories: Repositories,
    scheduling: SchedulingService,
    reports: ScheduleReportService,
    editGuard: SchedulingEditGuard,
) {
    route("/api/v1") {
        employeeRoutes(repositories, editGuard)
        shiftRoutes(repositories, editGuard)
        scheduleRoutes(scheduling, reports)
    }
}
