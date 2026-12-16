package com.tevnei.shiftplan.server

import com.tevnei.shiftplan.domain.SchedulingContext
import com.tevnei.shiftplan.domain.SchedulingEngine
import com.tevnei.shiftplan.server.persistence.Repositories
import com.tevnei.shiftplan.server.persistence.SqliteDatabase
import com.tevnei.shiftplan.server.scheduling.SchedulingService
import com.tevnei.shiftplan.shared.Assignment
import com.tevnei.shiftplan.shared.AssignmentId
import com.tevnei.shiftplan.shared.Availability
import com.tevnei.shiftplan.shared.AvailabilityId
import com.tevnei.shiftplan.shared.Employee
import com.tevnei.shiftplan.shared.EmployeeId
import com.tevnei.shiftplan.shared.RecommendationRequest
import com.tevnei.shiftplan.shared.Shift
import com.tevnei.shiftplan.shared.ShiftId
import com.tevnei.shiftplan.shared.UtcInstant
import java.nio.file.Files
import java.nio.file.Path
import java.time.ZoneOffset
import java.util.UUID
import jdk.jfr.Configuration
import jdk.jfr.Recording
import kotlin.system.measureNanoTime

private const val STAFF_COUNT = 400
private const val LIMIT = 20
private const val ROUNDS = 7
private const val BATCH = 10
private const val WARMUP = 30
private const val WEEKLY_MAX = 2400
private const val MINUTES = 60

private fun seed(db: SqliteDatabase, repos: Repositories): Shift {
    val start = UtcInstant.parse("2099-01-05T08:00:00Z")
    val mid = UtcInstant.parse("2099-01-05T09:00:00Z")
    val end = UtcInstant.parse("2099-01-05T10:00:00Z")
    val target = Shift(ShiftId(UUID(0, 0).toString()), "cook", mid, end, 1)
    db.transaction { connection ->
        repos.shifts.save(connection, target)
        for (index in 1..STAFF_COUNT) {
            val id = UUID(0, index.toLong()).toString()
            val worker = EmployeeId(id)
            repos.employees.save(connection, Employee(worker, id, setOf("cook"), true, WEEKLY_MAX))
            repos.availabilities.save(connection, Availability(AvailabilityId(id), worker, start, end))
            repos.shifts.save(connection, Shift(ShiftId(id), "cook", start, mid, 1))
            repos.assignments.save(connection, Assignment(AssignmentId(id), ShiftId(id), worker))
        }
    }
    return target
}

fun main(args: Array<String>) {
    val directory = Files.createDirectories(Path.of(args.first()))
    val name = args.last()
    require(name.matches(Regex("[a-zA-Z0-9_-]+")))
    val file = Files.createTempFile(directory, "profile", ".db")
    try {
        SqliteDatabase(file).use { runProfile(it, directory.resolve(name)) }
    } finally {
        Files.deleteIfExists(file)
    }
}

private fun runProfile(db: SqliteDatabase, output: Path) {
    val repos = Repositories(db)
    val target = seed(db, repos)
    val request = RecommendationRequest(target.id, LIMIT)
    val engine = SchedulingEngine()
    val service = SchedulingService(db, repos, zone = ZoneOffset.UTC)
    fun snapshot() = db.read {
        SchedulingContext(repos.employees.all(it), repos.availabilities.all(it),
            repos.shifts.all(it), repos.assignments.all(it), ZoneOffset.UTC)
    }
    val context = snapshot()
    val expected = engine.recommend(target, context, LIMIT)
    check(expected.size == LIMIT)
    expected.forEachIndexed { i, item ->
        check(item.employeeId == EmployeeId(UUID(0, i + 1L).toString()))
        check(item.assignedMinutesInWeek == MINUTES && item.rank == i + 1)
    }
    val cases = linkedMapOf<String, () -> Unit>(
        "domain" to { check(engine.recommend(target, context, LIMIT) == expected) },
        "sqlite" to { check(snapshot().assignments.size == STAFF_COUNT) },
        "service" to { check(service.recommend(request).candidates == expected) },
    )
    repeat(WARMUP) { cases.values.forEach { it() } }
    Recording(Configuration.getConfiguration("profile")).use { recording ->
        recording.start()
        Files.newBufferedWriter(Path.of("$output.csv")).use { writer ->
            writer.appendLine("round,case,calls,total_ns")
            repeat(ROUNDS) { round ->
                cases.forEach { (label, action) ->
                    val elapsed = measureNanoTime { repeat(BATCH) { action() } }
                    writer.appendLine("${round + 1},$label,$BATCH,$elapsed")
                }
            }
        }
        recording.stop()
        recording.dump(Path.of("$output.jfr"))
    }
}
