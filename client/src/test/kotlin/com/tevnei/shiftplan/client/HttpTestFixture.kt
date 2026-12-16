package com.tevnei.shiftplan.client

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.LinkedBlockingQueue
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals

abstract class HttpTestFixture {
    protected val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    protected val url = "http://127.0.0.1:${server.address.port}/"
    protected val calls = LinkedBlockingQueue<Pair<String, String>>()
    protected val replies = LinkedBlockingQueue<Pair<Int, String>>()
    protected var responseType = "application/json; charset=UTF-8"
    protected val headers = LinkedBlockingQueue<Map<String, List<String>>>()

    init {
        server.createContext("/") { call ->
            call.use {
                val body = call.requestBody.readBytes().decodeToString()
                headers.add(call.requestHeaders.mapKeys { it.key.lowercase() })
                calls.add("${call.requestMethod} ${call.requestURI.path}" +
                    (call.requestURI.query?.let { query -> "?$query" } ?: "") to body)
                val (status, json) = checkNotNull(replies.poll(5, java.util.concurrent.TimeUnit.SECONDS))
                val bytes = json.encodeToByteArray()
                if (status != 204) call.responseHeaders.add("Content-Type", responseType)
                call.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
                call.responseBody.write(bytes)
            }
        }
        server.start()
    }

    @AfterEach
    fun close() {
        server.stop(0)
    }

    protected fun sent(request: String, json: String = "") {
        val (actual, body) = calls.remove()
        assertEquals(request.replace(" /", " /api/v1/"), actual)
        if (json.isEmpty()) {
            assertEquals("", body)
        } else {
            assertEquals(Json.parseToJsonElement(json), Json.parseToJsonElement(body))
        }
    }

}
