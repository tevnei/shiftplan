package com.tevnei.shiftplan.server.persistence

import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException

/** Owns the SQLite connection and initializes the v1 schema. */
class SqliteDatabase private constructor(private val connection: Connection) : AutoCloseable {
    constructor(databasePath: Path) : this(DriverManager.getConnection("jdbc:sqlite:$databasePath"))

    init {
        connection.createStatement().use { statement ->
            statement.execute("PRAGMA foreign_keys = ON")
            statement.execute("PRAGMA journal_mode = WAL")
            statement.execute("""CREATE TABLE IF NOT EXISTS employees (
                id TEXT PRIMARY KEY, display_name TEXT NOT NULL, role_ids TEXT NOT NULL,
                active INTEGER NOT NULL CHECK(active IN (0,1)),
                max_weekly_minutes INTEGER NOT NULL CHECK(max_weekly_minutes BETWEEN 1 AND 2400))""")
            statement.execute("""CREATE TABLE IF NOT EXISTS availabilities (
                id TEXT PRIMARY KEY, employee_id TEXT NOT NULL REFERENCES employees(id) ON DELETE CASCADE,
                starts_at TEXT NOT NULL, ends_at TEXT NOT NULL, CHECK(starts_at < ends_at))""")
            statement.execute("""CREATE TABLE IF NOT EXISTS shifts (
                id TEXT PRIMARY KEY, required_role_id TEXT NOT NULL,
                starts_at TEXT NOT NULL, ends_at TEXT NOT NULL,
                required_headcount INTEGER NOT NULL CHECK(required_headcount > 0),
                CHECK(starts_at < ends_at))""")
            statement.execute("""CREATE TABLE IF NOT EXISTS assignments (
                id TEXT PRIMARY KEY, shift_id TEXT NOT NULL REFERENCES shifts(id) ON DELETE RESTRICT,
                employee_id TEXT NOT NULL REFERENCES employees(id) ON DELETE RESTRICT,
                UNIQUE(shift_id, employee_id))""")
            statement.execute(
                "CREATE INDEX IF NOT EXISTS idx_availability_employee_time " +
                    "ON availabilities(employee_id, starts_at, ends_at)",
            )
            statement.execute("CREATE INDEX IF NOT EXISTS idx_assignments_employee ON assignments(employee_id)")
            statement.execute("CREATE INDEX IF NOT EXISTS idx_assignments_shift ON assignments(shift_id)")
        }
    }

    @Synchronized
    fun <T> read(block: (Connection) -> T): T = block(connection)

    /** Serializes writers and rolls back the complete operation on failure. */
    @Synchronized
    // Catch all failures here so every unsuccessful transaction rolls back before the original is rethrown.
    @Suppress("TooGenericExceptionCaught")
    fun <T> transaction(block: (Connection) -> T): T {
        check(connection.autoCommit) { "Nested transactions are unsupported." }
        connection.autoCommit = false
        var committed = false
        var originalFailure: Throwable? = null
        try {
            val result = block(connection)
            connection.commit()
            committed = true
            return result
        } catch (failure: Throwable) {
            originalFailure = failure
            throw failure
        } finally {
            if (committed || rollbackPreservingFailure(originalFailure)) restoreAutoCommit(originalFailure)
        }
    }

    private fun rollbackPreservingFailure(originalFailure: Throwable?): Boolean {
        try {
            connection.rollback()
            return true
        } catch (rollbackFailure: SQLException) {
            if (originalFailure == null) throw rollbackFailure
            originalFailure.addSuppressed(rollbackFailure)
            // Enabling auto-commit here could commit the failed operation.
            runCatching { connection.close() }.onFailure(originalFailure::addSuppressed)
            return false
        }
    }

    private fun restoreAutoCommit(originalFailure: Throwable?) {
        try {
            connection.autoCommit = true
        } catch (restoreFailure: SQLException) {
            if (originalFailure == null) throw restoreFailure
            originalFailure.addSuppressed(restoreFailure)
        }
    }

    @Synchronized
    override fun close() = connection.close()

    companion object {
        @JvmSynthetic
        fun usingConnection(connection: Connection) = SqliteDatabase(connection)
    }
}
