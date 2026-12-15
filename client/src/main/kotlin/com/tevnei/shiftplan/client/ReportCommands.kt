package com.tevnei.shiftplan.client

import com.github.ajalt.clikt.core.subcommands

internal fun reportCommands() = Group("report", "View weekly reports in the server time zone.").subcommands(
    WeeklySchedule(),
    WeeklyHours(),
    UnfilledShifts(),
)

private class WeeklySchedule : Operation("weekly-schedule", "Show shifts and confirmed assignments.") {
    private val start by week()
    override suspend fun execute(client: ShiftPlanClient) =
        show(client.reports.weeklySchedule(start)) {
            scheduleTable(it)
        }
}

private class WeeklyHours : Operation("weekly-hours", "Show assigned minutes per active employee.") {
    private val start by week()
    override suspend fun execute(client: ShiftPlanClient) =
        show(client.reports.weeklyHours(start)) {
            hoursTable(it)
        }
}

private class UnfilledShifts : Operation("unfilled-shifts", "Show shifts with open places.") {
    private val start by week()
    override suspend fun execute(client: ShiftPlanClient) =
        show(client.reports.unfilledShifts(start)) {
            unfilledTable(it)
        }
}
