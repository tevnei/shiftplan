package com.tevnei.shiftplan.client

import com.github.ajalt.clikt.core.terminal
import com.github.ajalt.mordant.rendering.BorderType
import com.github.ajalt.mordant.table.table
import com.tevnei.shiftplan.shared.UtcInstant
import java.time.format.DateTimeFormatter
import java.time.ZoneOffset

private val utcMinute = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withZone(ZoneOffset.UTC)

private const val MINUTES_PER_HOUR = 60

internal fun duration(minutes: Long) = "${minutes / MINUTES_PER_HOUR}h ${minutes % MINUTES_PER_HOUR}m"

internal fun interval(from: UtcInstant, to: UtcInstant) =
    listOf(from, to).joinToString("\n") { utcMinute.format(it.value) }

internal fun Operation.grid(title: String, columns: List<String>, rows: List<List<String>>): String {
    if (rows.isEmpty()) return "$title\nNo results."
    val widget = table {
        borderType = BorderType.ASCII
        header { rowFrom(columns) }
        body { rows.forEach { rowFrom(it) } }
    }
    return "$title\n${currentContext.terminal.render(widget)}"
}
