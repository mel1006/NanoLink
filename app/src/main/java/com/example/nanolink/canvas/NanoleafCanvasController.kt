package com.example.nanolink.canvas

import android.content.Context
import com.example.nanolink.domain.CanvasController
import com.example.nanolink.domain.CanvasFailure
import com.example.nanolink.domain.CanvasResult
import com.example.nanolink.domain.ControllerCredentials
import com.example.nanolink.domain.ControllerIdentity
import com.example.nanolink.domain.DiscoveredController
import com.example.nanolink.domain.PairedController
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.Strictness
import java.time.Duration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

class NanoleafCanvasController internal constructor(
    private val lanAllowed: () -> Boolean,
    private val discovery: () -> Flow<List<DiscoveredController>>,
    private val http: CanvasHttp,
) : CanvasController {
    constructor(context: Context) : this(
        lanAllowed = { CanvasLanAccess.isGranted(context.applicationContext) },
        discovery = CanvasDiscovery(context.applicationContext)::discover,
        http = CanvasHttp(),
    )

    private val lightCommands = Mutex()

    override suspend fun pair(host: String): CanvasResult<ControllerCredentials> = runRequest {
        val address = requireLocalHost(host)
        val token = parseObject(http.postNew(address)).requiredString("auth_token")
        verifyToken(token)
        val identity = readIdentity(address, token)
        ControllerCredentials(PairedController(address, identity, CANVAS_PORT), token)
    }

    override suspend fun identify(
        credentials: ControllerCredentials,
        host: String,
    ): CanvasResult<ControllerIdentity> = runRequest {
        val address = requireLocalHost(host)
        val paired = pairedHost(credentials)
        // Reading the serial number requires authentication. At a different address the
        // caller must pair with a fresh token and compare the reported serial number.
        if (address != paired) throw CanvasRequestException(CanvasFailure.PAIRING_REJECTED)
        val identity = readIdentity(paired, credentials.token)
        if (identity.id != credentials.controller.identity.id) {
            throw CanvasRequestException(CanvasFailure.IDENTITY_MISMATCH)
        }
        identity
    }

    override suspend fun testLight(credentials: ControllerCredentials): CanvasResult<Unit> =
        lightCommands.withLock {
            runRequest {
                val host = pairedHost(credentials)
                startWarmWhite(host, credentials.token, TEST_BRIGHTNESS)
            }
        }

    override suspend fun fade(
        credentials: ControllerCredentials,
        startBrightness: Int,
        targetBrightness: Int,
        duration: Duration,
    ): CanvasResult<Unit> {
        if (startBrightness !in 1..100 || targetBrightness !in startBrightness..100 ||
            duration.isZero || duration.isNegative || duration.seconds > Int.MAX_VALUE
        ) {
            return CanvasResult.Failure(CanvasFailure.UNSUPPORTED)
        }

        return withTimeoutOrNull(duration.toMillis().coerceAtLeast(1)) {
            lightCommands.withLock {
                runRequest {
                    val host = pairedHost(credentials)
                    startWarmWhite(host, credentials.token, startBrightness)
                    putBrightness(host, credentials.token, targetBrightness, duration.seconds.toInt())
                }
            }
        } ?: CanvasResult.Failure(CanvasFailure.UNREACHABLE)
    }

    override fun discover(): Flow<List<DiscoveredController>> = discovery()

    private suspend fun readIdentity(host: String, token: String): ControllerIdentity {
        requireLanAccess()
        val info = parseObject(http.getInfo(host, token))
        val model = info.requiredString("model")
        if (model != CANVAS_MODEL) throw CanvasRequestException(CanvasFailure.UNSUPPORTED)
        return ControllerIdentity(
            id = info.requiredString("serialNo"),
            name = info.requiredString("name"),
            model = model,
            firmware = info.requiredString("firmwareVersion"),
        )
    }

    private suspend fun putBrightness(host: String, token: String, value: Int, seconds: Int = 0) {
        requireLanAccess()
        val fields = JsonObject().apply {
            addProperty("value", value)
            if (seconds > 0) addProperty("duration", seconds)
        }
        val body = JsonObject().apply { add("brightness", fields) }
        http.putState(host, token, body.toString())
    }

    private suspend fun startWarmWhite(host: String, token: String, brightness: Int) {
        putBrightness(host, token, brightness)
        requireLanAccess()
        http.putState(host, token, """{"ct":{"value":$WAKE_COLOR_KELVIN}}""")
        requireLanAccess()
        http.putState(host, token, """{"on":{"value":true}}""")
    }

    private fun pairedHost(credentials: ControllerCredentials): String {
        if (credentials.controller.port != CANVAS_PORT) {
            throw CanvasRequestException(CanvasFailure.INVALID_ADDRESS)
        }
        verifyToken(credentials.token)
        return requireLocalHost(credentials.controller.host)
    }

    private fun verifyToken(token: String) {
        if (token == "new" || !TOKEN.matches(token)) {
            throw CanvasRequestException(CanvasFailure.INVALID_TOKEN)
        }
    }

    private fun requireLocalHost(host: String): String =
        localCanvasHost(host) ?: throw CanvasRequestException(CanvasFailure.INVALID_ADDRESS)

    private fun requireLanAccess() {
        if (!lanAllowed()) throw CanvasRequestException(CanvasFailure.LAN_PERMISSION_REQUIRED)
    }

    private suspend fun <T> runRequest(block: suspend () -> T): CanvasResult<T> = try {
        requireLanAccess()
        CanvasResult.Success(block())
    } catch (e: CanvasRequestException) {
        val reason = if (lanAllowed()) e.reason else CanvasFailure.LAN_PERMISSION_REQUIRED
        CanvasResult.Failure(reason)
    } catch (_: JsonParseException) {
        CanvasResult.Failure(CanvasFailure.UNKNOWN)
    }

    private fun parseObject(json: String): JsonObject =
        JSON.fromJson(json, JsonObject::class.java) ?: throw CanvasRequestException(CanvasFailure.UNKNOWN)

    private fun JsonObject.requiredString(key: String): String {
        val value = get(key)
        if (value?.isJsonPrimitive == true && value.asJsonPrimitive.isString) {
            value.asString.takeIf { it.isNotBlank() }?.let { return it }
        }
        throw CanvasRequestException(CanvasFailure.UNKNOWN)
    }

    private companion object {
        const val CANVAS_MODEL = "NL29"
        const val WAKE_COLOR_KELVIN = 2700
        const val TEST_BRIGHTNESS = 20
        val TOKEN = Regex("[A-Za-z0-9_-]{1,256}")
        val JSON = GsonBuilder().setStrictness(Strictness.STRICT).create()
    }
}
