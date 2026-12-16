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
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.nio.file.Files
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class RepositoryTest {
    @Test
    fun `repositories persist and reload contract models`() {
        val path = Files.createTempFile("shiftplan", ".db")
        SqliteDatabase(path).use { database ->
            val repositories = Repositories(database)
            val employee = Employee(
                EmployeeId("00000000-0000-0000-0000-000000000001"),
                "Ava Chen",
                setOf("barista", "cashier"),
                true,
                1200,
            )
            repositories.employees.save(employee)
            assertEquals(employee, repositories.employees.get(employee.id))

            val availability = Availability(
                AvailabilityId("00000000-0000-0000-0000-000000000002"),
                employee.id,
                instant("2026-12-14T09:00:00Z"),
                instant("2026-12-14T17:00:00Z"),
            )
            repositories.availabilities.save(availability)
            assertEquals(listOf(availability), repositories.availabilities.byEmployee(employee.id))

            val shift = Shift(
                ShiftId("00000000-0000-0000-0000-000000000003"),
                "barista",
                availability.startsAt,
                availability.endsAt,
                1,
            )
            repositories.shifts.save(shift)
            assertEquals(shift, repositories.shifts.get(shift.id))

            val assignment = Assignment(
                AssignmentId("00000000-0000-0000-0000-000000000004"),
                shift.id,
                employee.id,
            )
            repositories.assignments.save(assignment)
            assertEquals(listOf(assignment), repositories.assignments.all())
            assertThrows(SQLException::class.java) { repositories.employees.delete(employee.id) }
            val jobs = repositories.assignments
            database.read { connection ->
                assertEquals(listOf(assignment), jobs.forWeek(connection, shift.startsAt, shift.endsAt))
                val nextDay = instant("2026-12-15T00:00:00Z")
                assertEquals(emptyList<Assignment>(), jobs.forWeek(connection, shift.endsAt, nextDay))
                assertThrows(IllegalStateException::class.java) {
                    jobs.replace(connection, assignment.copy(id = AssignmentId("missing")))
                }
            }
            assertEquals(listOf(availability), repositories.availabilities.all())
            jobs.delete(assignment.id)
            repositories.availabilities.delete(availability.id)
            assertEquals(emptyList<Assignment>(), jobs.all())
            assertEquals(emptyList<Availability>(), repositories.availabilities.all())
        }
        Files.deleteIfExists(path)
    }

    @Test
    fun `nested transaction is rejected and connection remains usable`() {
        val path = Files.createTempFile("nested", ".db")
        SqliteDatabase(path).use { db ->
            assertThrows(IllegalStateException::class.java) { db.transaction { db.transaction { } } }
            assertEquals(true, db.read { it.autoCommit })
            assertEquals(false, db.transaction { it.autoCommit })
        }
        Files.deleteIfExists(path)
    }

    @Test
    fun `transaction rolls back all writes on failure`() {
        val path = Files.createTempFile("shiftplan", ".db")
        SqliteDatabase(path).use { database ->
            assertThrows(IllegalStateException::class.java) {
                database.transaction { connection ->
                    connection.createStatement().use { statement ->
                        statement.execute("INSERT INTO employees VALUES('id','name','[]',1,60)")
                    }
                    error("rollback")
                }
            }
            val employeeCount = database.read { connection ->
                connection.createStatement().use { statement ->
                    statement.executeQuery("SELECT count(*) FROM employees").use { rows -> rows.getInt(1) }
                }
            }
            assertEquals(0, employeeCount)
        }
        Files.deleteIfExists(path)
    }

    @Test
    fun `transaction rolls back for any throwable and retains original when rollback fails`() {
        val path = Files.createTempFile("shiftplan", ".db")
        val originalFailure = object : LinkageError("original") {}
        val rollbackFailure = SQLException("rollback failed")
        val connection = failingRollbackConnection(DriverManager.getConnection("jdbc:sqlite:$path"), rollbackFailure)
        val databaseWithFailingRollback = SqliteDatabase.usingConnection(connection)

        val thrown = assertThrows(LinkageError::class.java) {
            databaseWithFailingRollback.transaction { transactionConnection ->
                transactionConnection.createStatement().use { statement ->
                    statement.execute("INSERT INTO employees VALUES('id','name','[]',1,60)")
                }
                throw originalFailure
            }
        }

        assertEquals(originalFailure, thrown)
        assertEquals(listOf(rollbackFailure), thrown.suppressed.toList())
        databaseWithFailingRollback.close()
        SqliteDatabase(path).use { assertEquals(0, Repositories(it).employees.all().size) }
        Files.deleteIfExists(path)
    }

    private fun failingRollbackConnection(
        connection: Connection,
        rollbackException: SQLException,
    ): Connection =
        Proxy.newProxyInstance(
            Connection::class.java.classLoader,
            arrayOf(Connection::class.java),
        ) { _, method, arguments ->
            if (method.name == "rollback") throw rollbackException
            try {
                method.invoke(connection, *(arguments ?: emptyArray()))
            } catch (exception: InvocationTargetException) {
                throw exception.targetException
            }
        } as Connection

    private fun instant(value: String) = UtcInstant(Instant.parse(value))
}
