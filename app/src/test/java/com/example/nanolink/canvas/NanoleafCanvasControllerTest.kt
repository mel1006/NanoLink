package com.example.nanolink.canvas

import com.example.nanolink.domain.CanvasFailure
import com.example.nanolink.domain.CanvasResult
import com.example.nanolink.domain.ControllerCredentials
import com.example.nanolink.domain.ControllerIdentity
import com.example.nanolink.domain.PairedController
import com.google.gson.JsonParser
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NanoleafCanvasControllerTest {
    private val simulator = SimulatedCanvas()
    private val controller = simulator.controller()

    @After
    fun stopSimulator() = simulator.close()

    @Test
    fun manualPairingReadsIdentityWithoutSwitchingOn() = runBlocking {
        assertEquals(CanvasResult.Success(CREDENTIALS), controller.pair("  $HOST "))
        assertEquals(
            listOf("POST /api/v1/new", "GET /api/v1/$TOKEN"),
            simulator.requests.map { it.methodAndPath },
        )
        assertFalse(CREDENTIALS.toString().contains(TOKEN))
    }

    @Test
    fun lightTestSetsBrightnessAndWarmWhiteBeforePowerOn() = runBlocking {
        assertEquals(CanvasResult.Success(Unit), controller.testLight(CREDENTIALS))
        assertEquals(
            listOf(
                """{"brightness":{"value":20}}""",
                """{"ct":{"value":2700}}""",
                """{"on":{"value":true}}""",
            ),
            simulator.stateCommands(),
        )
    }

    @Test
    fun fadesUseControllerTimedDurationInSeconds() = runBlocking {
        for (seconds in listOf(10L, 600L, 1_800L, 3_600L)) {
            simulator.requests.clear()
            val result = controller.fade(CREDENTIALS, 4, 65, Duration.ofSeconds(seconds, 500_000_000))

            assertEquals(CanvasResult.Success(Unit), result)
            assertEquals(
                listOf(
                    """{"brightness":{"value":4}}""",
                    """{"ct":{"value":2700}}""",
                    """{"on":{"value":true}}""",
                    """{"brightness":{"value":65,"duration":$seconds}}""",
                ),
                simulator.stateCommands(),
            )
        }
    }

    @Test
    fun deniedTokenStopsTheSequenceAtTheRejectedCommand() = runBlocking {
        simulator.respond = { exchange ->
            if (simulator.requests.size == 2) exchange.reply(401) else exchange.reply(204)
        }

        assertEquals(
            CanvasResult.Failure(CanvasFailure.INVALID_TOKEN),
            controller.fade(CREDENTIALS, 4, 65, Duration.ofMinutes(30)),
        )
        assertEquals(2, simulator.stateCommands().size)
    }

    @Test
    fun pairingWindowDeniedIsDifferentFromExpiredStoredToken() = runBlocking {
        simulator.respond = { it.reply(403) }
        assertEquals(CanvasResult.Failure(CanvasFailure.PAIRING_REJECTED), controller.pair(HOST))
        assertEquals(listOf("POST /api/v1/new"), simulator.requests.map { it.methodAndPath })
    }

    @Test
    fun timeoutAbortsBeforePowerOn() = runBlocking {
        val release = CountDownLatch(1)
        simulator.respond = { exchange ->
            release.await(5, TimeUnit.SECONDS)
            exchange.reply(204)
        }
        try {
            assertEquals(
                CanvasResult.Failure(CanvasFailure.UNREACHABLE),
                simulator.controller(timeoutMillis = 300)
                    .fade(CREDENTIALS, 4, 65, Duration.ofMinutes(30)),
            )
            assertEquals(listOf("""{"brightness":{"value":4}}"""), simulator.stateCommands())
        } finally {
            release.countDown()
        }
    }

    @Test
    fun authenticatedRedirectIsNeverFollowed() = runBlocking {
        simulator.respond = {
            it.responseHeaders.add("Location", "/redirect-target/$TOKEN")
            it.reply(307)
        }
        assertEquals(CanvasResult.Failure(CanvasFailure.UNKNOWN), controller.testLight(CREDENTIALS))
        assertEquals(listOf("PUT /api/v1/$TOKEN/state"), simulator.requests.map { it.methodAndPath })
    }

    @Test
    fun changingAddressRequiresFreshPairingWithoutSendingStoredToken() = runBlocking {
        assertEquals(
            CanvasResult.Failure(CanvasFailure.PAIRING_REJECTED),
            controller.identify(CREDENTIALS, "192.168.10.13"),
        )
        assertTrue(simulator.requests.isEmpty())
    }

    @Test
    fun identifyValidatesTheSerialNumberAtThePairedAddress() = runBlocking {
        assertEquals(CanvasResult.Success(IDENTITY), controller.identify(CREDENTIALS, HOST))

        simulator.respond = { it.reply(200, PANEL_INFO.replace(IDENTITY.id, "different")) }
        assertEquals(
            CanvasResult.Failure(CanvasFailure.IDENTITY_MISMATCH),
            controller.identify(CREDENTIALS, HOST),
        )
        assertEquals(List(2) { "GET /api/v1/$TOKEN" }, simulator.requests.map { it.methodAndPath })
    }

    @Test
    fun pairingRejectsAnotherNanoleafModel() = runBlocking {
        simulator.respond = {
            if (it.requestMethod == "POST") {
                it.reply(200, """{"auth_token":"$TOKEN"}""")
            } else {
                it.reply(200, PANEL_INFO.replace("NL29", "NL42"))
            }
        }
        assertEquals(CanvasResult.Failure(CanvasFailure.UNSUPPORTED), controller.pair(HOST))
    }

    @Test
    fun missingLanPermissionPreventsAnyHttpRequest() = runBlocking {
        assertEquals(
            CanvasResult.Failure(CanvasFailure.LAN_PERMISSION_REQUIRED),
            simulator.controller(lanAllowed = { false }).testLight(CREDENTIALS),
        )
        assertTrue(simulator.requests.isEmpty())
    }

    @Test
    fun onlyNumericLocalAddressesAreAccepted() = runBlocking {
        val badHosts = listOf(
            "8.8.8.8", "192.168.01.1", "localhost", "nanoleaf.local", "127.0.0.1",
            "192.168.10.12:16021", "http://192.168.10.12", "192.168.256.12", "192.168.10.12@8.8.8.8",
            "2001:4860:4860::8888", "::ffff:192.168.10.12", "fc00:::1",
        )
        for (host in badHosts) {
            assertEquals(host, CanvasResult.Failure(CanvasFailure.INVALID_ADDRESS), controller.pair(host))
        }
        assertTrue(simulator.requests.isEmpty())
        assertEquals("10.0.0.1", localCanvasHost("10.0.0.1"))
        assertEquals("172.31.0.1", localCanvasHost("172.31.0.1"))
        assertEquals("169.254.0.1", localCanvasHost("169.254.0.1"))
        assertEquals("fd00:0:0:0:0:0:0:1", localCanvasHost("[fd00::1]"))
    }

    internal class SimulatedCanvas {
        val requests = CopyOnWriteArrayList<RecordedRequest>()

        @Volatile
        var respond: (HttpExchange) -> Unit = {
            when ("${it.requestMethod} ${it.requestURI.path}") {
                "POST /api/v1/new" -> it.reply(200, """{"auth_token":"$TOKEN"}""")
                "GET /api/v1/$TOKEN" -> it.reply(200, PANEL_INFO)
                "PUT /api/v1/$TOKEN/state" -> it.reply(204)
                else -> it.reply(404)
            }
        }

        private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { exchange ->
                exchange.use {
                    requests.add(
                        RecordedRequest(
                            "${exchange.requestMethod} ${exchange.requestURI.path}",
                            exchange.requestBody.readBytes().decodeToString(),
                        ),
                    )
                    respond(exchange)
                }
            }
            start()
        }

        fun controller(
            timeoutMillis: Long = 1_500,
            lanAllowed: () -> Boolean = { true },
        ): NanoleafCanvasController {
            val builder = OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                check(request.url.port == CANVAS_PORT)
                val localUrl = request.url.newBuilder().host("127.0.0.1").port(server.address.port).build()
                chain.proceed(request.newBuilder().url(localUrl).build())
            }
            return NanoleafCanvasController(lanAllowed, { emptyFlow() }, CanvasHttp(builder, timeoutMillis))
        }

        fun stateCommands(): List<String> = requests.map {
            assertEquals("PUT /api/v1/$TOKEN/state", it.methodAndPath)
            JsonParser.parseString(it.body).toString()
        }

        fun close() = server.stop(0)
    }

    internal data class RecordedRequest(val methodAndPath: String, val body: String)

    private companion object {
        const val HOST = "192.168.10.12"
        const val TOKEN = "simulated-token"
        const val PANEL_INFO = """{"name":"Hall","serialNo":"CANVAS-12","model":"NL29","firmwareVersion":"9.9.9"}"""
        val IDENTITY = ControllerIdentity("CANVAS-12", "Hall", "NL29", "9.9.9")
        val CREDENTIALS = ControllerCredentials(PairedController(HOST, IDENTITY), TOKEN)

        fun HttpExchange.reply(status: Int, body: String = "") {
            val bytes = body.encodeToByteArray()
            if (bytes.isEmpty()) {
                sendResponseHeaders(status, -1)
            } else {
                sendResponseHeaders(status, bytes.size.toLong())
                responseBody.write(bytes)
            }
        }
    }
}
