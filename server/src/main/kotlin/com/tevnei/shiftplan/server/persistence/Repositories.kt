package com.tevnei.shiftplan.server.persistence

import com.tevnei.shiftplan.shared.Assignment
import com.tevnei.shiftplan.shared.AssignmentId
import com.tevnei.shiftplan.shared.Availability
import com.tevnei.shiftplan.shared.AvailabilityId
import com.tevnei.shiftplan.shared.Employee
import com.tevnei.shiftplan.shared.EmployeeId
import com.tevnei.shiftplan.shared.Shift
import com.tevnei.shiftplan.shared.ShiftId
import com.tevnei.shiftplan.shared.UtcInstant
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.time.Instant
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** SQLite repositories return shared contract models and keep SQL details in server. */
class Repositories(internal val database: SqliteDatabase) {
    val employees = EmployeeRepository(database)
    val availabilities = AvailabilityRepository(database)
    val shifts = ShiftRepository(database)
    val assignments = AssignmentRepository(database)
}

class EmployeeRepository(private val database: SqliteDatabase) {
    fun all(): List<Employee> = database.read { connection ->
        connection.query("SELECT * FROM employees ORDER BY id", mapper = ResultSet::employee)
    }

    fun all(connection: Connection): List<Employee> =
        connection.query("SELECT * FROM employees ORDER BY id", mapper = ResultSet::employee)

    fun get(id: EmployeeId): Employee? = database.read { connection ->
        connection.queryOne("SELECT * FROM employees WHERE id=?", id.value, ResultSet::employee)
    }

    fun find(active: Boolean?, roleId: String?): List<Employee> = database.read { connection ->
        connection.query("SELECT * FROM employees ORDER BY id", mapper = ResultSet::employee)
            .filter { (active == null || it.active == active) && (roleId == null || roleId in it.roleIds) }
    }

    fun save(connection: Connection, value: Employee) {
        connection.prepareStatement(
            """INSERT INTO employees VALUES(?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET
                display_name=excluded.display_name, role_ids=excluded.role_ids,
                active=excluded.active, max_weekly_minutes=excluded.max_weekly_minutes""",
        ).use { statement ->
            statement.bind(
                value.id.value, value.displayName, Json.encodeToString(value.roleIds.sorted()),
                value.active, value.maxWeeklyMinutes,
            )
            statement.executeUpdate()
        }
    }

    fun save(value: Employee) = database.transaction { connection ->
        connection.prepareStatement(
            """INSERT INTO employees VALUES(?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET
                display_name=excluded.display_name, role_ids=excluded.role_ids,
                active=excluded.active, max_weekly_minutes=excluded.max_weekly_minutes""",
        ).use { statement ->
            statement.bind(
                value.id.value,
                value.displayName,
                Json.encodeToString(value.roleIds.sorted()),
                value.active,
                value.maxWeeklyMinutes,
            )
            statement.executeUpdate()
        }
    }

    fun delete(id: EmployeeId) = database.transaction { connection ->
        connection.delete("DELETE FROM employees WHERE id=?", id.value)
    }
}

class AvailabilityRepository(private val database: SqliteDatabase) {
    fun all(connection: Connection): List<Availability> =
        connection.query("SELECT * FROM availabilities ORDER BY id", mapper = ResultSet::availability)

    fun all(): List<Availability> = database.read { connection ->
        connection.query("SELECT * FROM availabilities ORDER BY id", mapper = ResultSet::availability)
    }

    fun byEmployee(employeeId: EmployeeId): List<Availability> = database.read { connection ->
        connection.query(
            "SELECT * FROM availabilities WHERE employee_id=? ORDER BY id",
            employeeId.value,
            mapper = ResultSet::availability,
        )
    }

    fun get(id: AvailabilityId): Availability? = database.read { connection ->
        connection.queryOne("SELECT * FROM availabilities WHERE id=?", id.value, ResultSet::availability)
    }

    fun save(connection: Connection, value: Availability) {
        connection.prepareStatement(
            "INSERT INTO availabilities VALUES(?,?,?,?) ON CONFLICT(id) DO UPDATE SET " +
                "employee_id=excluded.employee_id, starts_at=excluded.starts_at, ends_at=excluded.ends_at",
        ).use { statement ->
            statement.bind(value.id.value, value.employeeId.value, value.startsAt.toString(), value.endsAt.toString())
            statement.executeUpdate()
        }
    }

    fun delete(connection: Connection, id: AvailabilityId) {
        connection.delete("DELETE FROM availabilities WHERE id=?", id.value)
    }

    fun save(value: Availability) = database.transaction { connection ->
        connection.prepareStatement(
            """INSERT INTO availabilities VALUES(?,?,?,?) ON CONFLICT(id) DO UPDATE SET
                employee_id=excluded.employee_id, starts_at=excluded.starts_at,
                ends_at=excluded.ends_at""",
        ).use { statement ->
            statement.bind(
                value.id.value,
                value.employeeId.value,
                value.startsAt.toString(),
                value.endsAt.toString(),
            )
            statement.executeUpdate()
        }
    }

    fun delete(id: AvailabilityId) = database.transaction { connection ->
        connection.delete("DELETE FROM availabilities WHERE id=?", id.value)
    }
}

class ShiftRepository(private val database: SqliteDatabase) {
    fun all(connection: Connection): List<Shift> =
        connection.query("SELECT * FROM shifts ORDER BY id", mapper = ResultSet::shift)

    fun all(): List<Shift> = database.read { connection ->
        connection.query("SELECT * FROM shifts ORDER BY id", mapper = ResultSet::shift)
    }

    fun get(id: ShiftId): Shift? = database.read { connection ->
        connection.queryOne("SELECT * FROM shifts WHERE id=?", id.value, ResultSet::shift)
    }

    fun overlapping(from: UtcInstant, to: UtcInstant): List<Shift> = database.read { connection ->
        connection.query(
            "SELECT * FROM shifts WHERE starts_at < ? AND ends_at > ? ORDER BY id",
            to.toString(),
            from.toString(),
            mapper = ResultSet::shift,
        )
    }

    fun save(connection: Connection, value: Shift) {
        connection.prepareStatement(
            """INSERT INTO shifts VALUES(?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET
                required_role_id=excluded.required_role_id, starts_at=excluded.starts_at,
                ends_at=excluded.ends_at, required_headcount=excluded.required_headcount""",
        ).use { statement ->
            statement.bind(value.id.value, value.requiredRoleId, value.startsAt.toString(),
                value.endsAt.toString(), value.requiredHeadcount)
            statement.executeUpdate()
        }
    }

    fun save(value: Shift) = database.transaction { connection ->
        connection.prepareStatement(
            """INSERT INTO shifts VALUES(?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET
                required_role_id=excluded.required_role_id, starts_at=excluded.starts_at,
                ends_at=excluded.ends_at, required_headcount=excluded.required_headcount""",
        ).use { statement ->
            statement.bind(
                value.id.value,
                value.requiredRoleId,
                value.startsAt.toString(),
                value.endsAt.toString(),
                value.requiredHeadcount,
            )
            statement.executeUpdate()
        }
    }

    fun delete(id: ShiftId) = database.transaction { connection ->
        connection.delete("DELETE FROM shifts WHERE id=?", id.value)
    }
}

class AssignmentRepository(private val database: SqliteDatabase) {
    fun all(connection: Connection): List<Assignment> =
        connection.query("SELECT * FROM assignments ORDER BY id", mapper = ResultSet::assignment)

    fun get(connection: Connection, id: AssignmentId): Assignment? =
        connection.queryOne("SELECT * FROM assignments WHERE id=?", id.value, ResultSet::assignment)

    fun all(): List<Assignment> = database.read { connection ->
        connection.query("SELECT * FROM assignments ORDER BY id", mapper = ResultSet::assignment)
    }

    fun forWeek(connection: Connection, start: UtcInstant, end: UtcInstant): List<Assignment> =
        connection.query(
            """SELECT a.* FROM assignments a JOIN shifts s ON s.id=a.shift_id
                WHERE s.starts_at >= ? AND s.starts_at < ? ORDER BY a.id""",
            start.toString(), end.toString(), mapper = ResultSet::assignment,
        )

    fun save(connection: Connection, value: Assignment) {
        connection.prepareStatement("INSERT INTO assignments VALUES(?,?,?)").use { statement ->
            statement.bind(value.id.value, value.shiftId.value, value.employeeId.value)
            statement.executeUpdate()
        }
    }

    fun replace(connection: Connection, value: Assignment) {
        connection.prepareStatement("UPDATE assignments SET employee_id=? WHERE id=?").use { statement ->
            statement.bind(value.employeeId.value, value.id.value)
            check(statement.executeUpdate() == 1) { "Assignment disappeared during replacement." }
        }
    }

    fun delete(connection: Connection, id: AssignmentId) {
        connection.delete("DELETE FROM assignments WHERE id=?", id.value)
    }

    fun save(value: Assignment) = database.transaction { connection ->
        connection.prepareStatement(
            """INSERT INTO assignments VALUES(?,?,?) ON CONFLICT(id) DO UPDATE SET
                shift_id=excluded.shift_id, employee_id=excluded.employee_id""",
        ).use { statement ->
            statement.bind(value.id.value, value.shiftId.value, value.employeeId.value)
            statement.executeUpdate()
        }
    }

    fun delete(id: AssignmentId) = database.transaction { connection ->
        connection.delete("DELETE FROM assignments WHERE id=?", id.value)
    }
}

private fun Connection.delete(sql: String, id: String) = prepareStatement(sql).use { statement ->
    statement.setString(1, id)
    statement.executeUpdate()
}

private inline fun <T> Connection.query(
    sql: String,
    vararg arguments: String,
    mapper: ResultSet.() -> T,
): List<T> = prepareStatement(sql).use { statement ->
    arguments.forEachIndexed { index, value -> statement.setString(index + 1, value) }
    statement.executeQuery().use { rows ->
        buildList { while (rows.next()) add(rows.mapper()) }
    }
}

private fun <T> Connection.queryOne(
    sql: String,
    argument: String,
    mapper: ResultSet.() -> T,
): T? = query(sql, argument, mapper = mapper).firstOrNull()

private fun PreparedStatement.bind(vararg values: Any?) {
    values.forEachIndexed { index, value -> setObject(index + 1, value) }
}

private fun ResultSet.employee() = Employee(
    id = EmployeeId(getString("id")),
    displayName = getString("display_name"),
    roleIds = Json.decodeFromString(getString("role_ids")),
    active = getInt("active") == 1,
    maxWeeklyMinutes = getInt("max_weekly_minutes"),
)

private fun ResultSet.availability() = Availability(
    id = AvailabilityId(getString("id")),
    employeeId = EmployeeId(getString("employee_id")),
    startsAt = UtcInstant(Instant.parse(getString("starts_at"))),
    endsAt = UtcInstant(Instant.parse(getString("ends_at"))),
)

private fun ResultSet.shift() = Shift(
    id = ShiftId(getString("id")),
    requiredRoleId = getString("required_role_id"),
    startsAt = UtcInstant(Instant.parse(getString("starts_at"))),
    endsAt = UtcInstant(Instant.parse(getString("ends_at"))),
    requiredHeadcount = getInt("required_headcount"),
)

private fun ResultSet.assignment() = Assignment(
    id = AssignmentId(getString("id")),
    shiftId = ShiftId(getString("shift_id")),
    employeeId = EmployeeId(getString("employee_id")),
)
