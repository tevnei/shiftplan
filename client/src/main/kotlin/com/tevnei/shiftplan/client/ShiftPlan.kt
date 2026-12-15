package com.tevnei.shiftplan.client

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.main
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.arguments.convert
import com.github.ajalt.clikt.parameters.options.convert
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.tevnei.shiftplan.shared.UtcInstant
import java.net.URI
import java.net.URISyntaxException
import java.time.DayOfWeek
import java.time.format.DateTimeParseException
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json

class ShiftPlan : CliktCommand(name = "shiftplan") {
    override val invokeWithoutSubcommand = true

    internal val asJson by option("--json", help = "Print successful results as JSON.").flag()

    private val serverUrl by option("--server", help = "Server base URL (default http://localhost:8080).")
        .convert {
            val uri = try {
                URI(it)
            } catch (error: URISyntaxException) {
                fail(error.reason)
            }
            val validPort = uri.port == -1 || uri.port in 1..MAX_PORT
            val validHost = uri.scheme in setOf("http", "https") && uri.host != null && validPort
            if (!validHost) fail("Expected an HTTP or HTTPS server base URL.")
            if (uri.query != null || uri.fragment != null || uri.userInfo != null) {
                fail("Omit credentials, query parameters and fragments from the server URL.")
            }
            it
        }.default("http://localhost:8080")

    init {
        subcommands(employeeCommands(), availabilityCommands(), shiftCommands(), scheduleCommands(), reportCommands())
    }

    override fun help(context: Context) =
        "Manage staff and schedules. Run without a command to check server health. " +
            "Use COMMAND --help for options. Example: shiftplan employee list --active true. " +
            "Exit codes: 0 success, 1 invalid input, 3 not found, 4 conflict, 5 unavailable, 6 server error."

    override fun run() {
        currentContext.findOrSetObject<ShiftPlan> { this }
        if (currentContext.invokedSubcommand == null) {
            echo(callServer {
                val result = health()
                if (asJson) json(result) else "OK  ${result.service.clean()} | ${result.status.clean()}"
            })
        }
    }

    internal fun callServer(action: suspend ShiftPlanClient.() -> String): String = try {
        runBlocking { ShiftPlanClient(serverUrl).use { it.action() } }
    } catch (failure: ClientException) {
        throw failure.cliError()
    }
}

private const val MAX_PORT = 65535

internal class Group(name: String, private val description: String) : CliktCommand(name = name) {
    override val printHelpOnEmptyArgs = true
    override fun help(context: Context) = description
    override fun run() = Unit
}

internal abstract class Operation(name: String, private val description: String) : CliktCommand(name = name) {
    private val root by requireObject<ShiftPlan>()
    override fun help(context: Context) = description
    final override fun run() = echo(root.callServer { execute(this) })
    abstract suspend fun execute(client: ShiftPlanClient): String

    internal val asJson get() = root.asJson

    protected inline fun <reified T> show(value: T, format: (T) -> String): String =
        if (asJson) json(value) else format(value)

    protected fun done(message: String): String =
        if (asJson) json(mapOf("message" to message)) else "OK  ${message.clean()}"

    protected fun resourceId(name: String) = argument(name).convert {
        if (it.isBlank() || it == "." || it == "..") fail("Expected a resource ID.")
        it
    }

    protected fun timestamp(name: String) = option(name, help = "UTC timestamp, e.g. 2026-12-14T09:00:00Z.")
        .convert {
            try {
                UtcInstant.parse(it)
            } catch (error: DateTimeParseException) {
                fail(error.message ?: "Invalid UTC timestamp.")
            } catch (error: IllegalArgumentException) {
                fail(error.message ?: "Expected a whole UTC minute.")
            }
        }

    protected fun week() = option("--week-start", help = "Monday in the server time zone (YYYY-MM-DD).")
        .convert {
            try {
                val date = LocalDate.parse(it)
                if (date.dayOfWeek != DayOfWeek.MONDAY) fail("Choose a Monday (YYYY-MM-DD).")
                date
            } catch (error: DateTimeParseException) {
                fail(error.message ?: "Expected YYYY-MM-DD.")
            }
        }.required()

    protected fun checkPatch(vararg values: Any?) {
        if (values.all { it == null }) throw UsageError("Provide at least one field to update.")
    }
}

internal inline fun <reified T> json(value: T): String = Json.encodeToString(value)

fun main(args: Array<String>) = ShiftPlan().main(args)
