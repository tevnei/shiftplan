package com.tevnei.shiftplan.client

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.main
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.help
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.runBlocking

class ShiftPlan : CliktCommand(name = "shiftplan") {
    override fun help(context: Context): String = "ShiftPlan staff scheduling CLI"

    private val serverUrl by option("--server")
        .help("ShiftPlan server base URL")
        .default("http://localhost:8080")

    override fun run() = runBlocking {
        val client = HttpClient(CIO)
        try {
            val response = client.get("${serverUrl.trimEnd('/')}/health")
            echo(response.bodyAsText())
        } finally {
            client.close()
        }
    }
}

fun main(args: Array<String>) = ShiftPlan().main(args)
