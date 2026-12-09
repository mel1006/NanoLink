package com.example.nanolink.canvas

import com.example.nanolink.domain.CanvasFailure
import java.io.IOException
import java.net.Proxy
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

internal const val CANVAS_PORT = 16021

internal class CanvasRequestException(val reason: CanvasFailure) : RuntimeException()

internal class CanvasHttp(
    builder: OkHttpClient.Builder = OkHttpClient.Builder(),
    timeoutMillis: Long = 1_500,
) {
    private val client = builder
        .proxy(Proxy.NO_PROXY)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .callTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
        .connectTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
        .readTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
        .writeTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
        .build()

    suspend fun postNew(host: String): String =
        request(host, listOf("new"), "POST", expectedStatus = 200, json = "")

    suspend fun getInfo(host: String, token: String): String =
        request(host, listOf(token), "GET", expectedStatus = 200)

    suspend fun putState(host: String, token: String, json: String) {
        request(host, listOf(token, "state"), "PUT", expectedStatus = 204, json = json)
    }

    private suspend fun request(
        host: String,
        path: List<String>,
        method: String,
        expectedStatus: Int,
        json: String? = null,
    ): String {
        val address = localCanvasHost(host)
            ?: throw CanvasRequestException(CanvasFailure.INVALID_ADDRESS)
        val url = HttpUrl.Builder()
            .scheme("http")
            .host(address)
            .port(CANVAS_PORT)
            .addPathSegments("api/v1")
            .apply { path.forEach { addPathSegment(it) } }
            .build()
        val request = Request.Builder()
            .url(url)
            .method(method, json?.toRequestBody(JSON))
            .build()

        // Never propagate OkHttp errors or server-defined text. They may contain the token URL.
        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWith(Result.failure(CanvasRequestException(CanvasFailure.UNREACHABLE)))
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = try {
                        Result.success(response.use { read(it, expectedStatus, method == "POST") })
                    } catch (e: CanvasRequestException) {
                        Result.failure(e)
                    } catch (_: IOException) {
                        Result.failure(CanvasRequestException(CanvasFailure.UNREACHABLE))
                    }
                    continuation.resumeWith(result)
                }
            })
        }
    }

    private fun read(response: Response, expectedStatus: Int, pairing: Boolean): String {
        if (response.code != expectedStatus) {
            val failure = when (response.code) {
                401, 403 -> if (pairing) CanvasFailure.PAIRING_REJECTED else CanvasFailure.INVALID_TOKEN
                422 -> if (pairing) CanvasFailure.PAIRING_REJECTED else CanvasFailure.UNSUPPORTED
                400, 404 -> CanvasFailure.UNSUPPORTED
                else -> CanvasFailure.UNKNOWN
            }
            throw CanvasRequestException(failure)
        }
        if (expectedStatus == 204) return ""
        val source = response.body?.source() ?: throw CanvasRequestException(CanvasFailure.UNKNOWN)
        if (source.request(MAX_JSON_BYTES + 1)) throw CanvasRequestException(CanvasFailure.UNKNOWN)
        return source.readUtf8()
    }

    private companion object {
        const val MAX_JSON_BYTES = 64L * 1024
        val JSON = "application/json".toMediaType()
    }
}
