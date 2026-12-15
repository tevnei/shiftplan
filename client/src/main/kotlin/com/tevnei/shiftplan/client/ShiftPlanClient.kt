package com.tevnei.shiftplan.client

import com.tevnei.shiftplan.shared.ApiErrorResponse
import com.tevnei.shiftplan.shared.HealthResponse
import io.ktor.client.engine.cio.CIO
import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.accept
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.contentType
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import java.io.Closeable
import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.SerializationException

sealed class ClientException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class HttpError(val status: HttpStatusCode, val error: ApiErrorResponse?, cause: Throwable? = null) :
        ClientException("HTTP $status: ${error?.message ?: "Unexpected error response"}", cause)

    class Unavailable(cause: IOException) : ClientException("Cannot reach the ShiftPlan server.", cause)

    class InvalidResponse(val status: HttpStatusCode, cause: Throwable? = null) :
        ClientException("Unexpected ShiftPlan response (HTTP $status).", cause)
}

class ShiftPlanClient(serverUrl: String) : Closeable {
    private val base = serverUrl.trimEnd('/')
    private val http = HttpClient(CIO) {
        followRedirects = false
        install(ContentNegotiation) { json(Json) }
        install(HttpTimeout) { requestTimeoutMillis = REQUEST_TIMEOUT_MS }
    }
    private val api = ApiTransport(http, "$base/api/v1")
    val employees = Employees(api)
    val availability = AvailabilityClient(api)
    val shifts = Shifts(api)
    val scheduling = Scheduling(api)
    val reports = Reports(api)

    suspend fun health(): HealthResponse = ApiTransport(http, base).get("health")

    override fun close() = http.close()
}

private const val REQUEST_TIMEOUT_MS = 15_000L

internal class ApiTransport(val http: HttpClient, val base: String) {
    suspend inline fun <reified T> get(path: String, configure: HttpRequestBuilder.() -> Unit = {}): T =
        exchange(path, HttpMethod.Get, HttpStatusCode.OK, configure)

    suspend inline fun <reified B, reified T> post(
        path: String,
        body: B,
        status: HttpStatusCode = HttpStatusCode.Created,
    ): T = exchange(path, HttpMethod.Post, status) { jsonBody(body) }

    suspend inline fun <reified B, reified T> patch(path: String, body: B): T =
        exchange(path, HttpMethod.Patch, HttpStatusCode.OK) { jsonBody(body) }

    suspend fun delete(path: String): Unit = exchange(path, HttpMethod.Delete, HttpStatusCode.NoContent) {}

    suspend inline fun <reified T> exchange(
        path: String,
        verb: HttpMethod,
        expected: HttpStatusCode,
        configure: HttpRequestBuilder.() -> Unit,
    ): T = try {
        val response = http.request("$base/$path") {
            method = verb
            accept(ContentType.Application.Json)
            configure()
        }
        val status = response.status
        val text = response.bodyAsBytes().decodeToString()
        if (!status.isSuccess()) throw httpError(status, text)
        val mediaType = response.headers[HttpHeaders.ContentType]?.substringBefore(';')?.trim()
        val jsonExpected = expected != HttpStatusCode.NoContent
        if (status != expected || (jsonExpected && !mediaType.equals("application/json", ignoreCase = true))) {
            throw ClientException.InvalidResponse(status)
        }
        if (T::class == Unit::class) Unit as T else decode<T>(status, text)
    } catch (failure: IOException) {
        currentCoroutineContext().ensureActive()
        throw ClientException.Unavailable(failure)
    }

    inline fun <reified B> HttpRequestBuilder.jsonBody(body: B) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    inline fun <reified T> decode(status: HttpStatusCode, text: String): T = try {
        Json.decodeFromString<T>(text)
    } catch (failure: SerializationException) {
        throw ClientException.InvalidResponse(status, failure)
    }

    fun httpError(status: HttpStatusCode, text: String): ClientException.HttpError = try {
        ClientException.HttpError(status, Json.decodeFromString<ApiErrorResponse>(text))
    } catch (failure: SerializationException) {
        ClientException.HttpError(status, null, failure)
    }
}
