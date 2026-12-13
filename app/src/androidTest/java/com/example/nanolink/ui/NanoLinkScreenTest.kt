package com.example.nanolink.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.nanolink.R
import com.example.nanolink.domain.CanvasFailure
import com.example.nanolink.domain.ControllerIdentity
import com.example.nanolink.domain.DashboardModel
import com.example.nanolink.domain.DashboardState
import com.example.nanolink.domain.DeliveryResult
import com.example.nanolink.domain.DeliveryStatus
import com.example.nanolink.domain.DiscoveredController
import com.example.nanolink.domain.Occurrence
import com.example.nanolink.domain.PairedController
import com.example.nanolink.domain.SunrisePlanner
import com.example.nanolink.domain.SyncSettings
import com.example.nanolink.ui.theme.NanoLinkTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NanoLinkScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun sectionsKeepDailyControlsAccessibleAndRememberPairingInput() {
        show(withAccess)

        compose.onNodeWithTag("sync").assertExists()
        compose.onNodeWithTag("lead-minutes").assertExists()
        compose.onNodeWithTag("preview").assertExists()
        compose.onNodeWithTag("canvas-ip").assertDoesNotExist()
        node(R.string.ui_last_result).assertDoesNotExist()

        node(R.string.ui_setup).performClick()
        compose.onNodeWithTag("sync").assertDoesNotExist()
        compose.onNodeWithTag("canvas-ip").performScrollTo().performTextInput("192.168.")
        node(R.string.ui_daily).performClick()
        compose.onNodeWithTag("sync").assertExists()
        node(R.string.ui_setup).performClick()
        compose.onNodeWithTag("canvas-ip").assertTextContains("192.168.")
    }

    @Test
    fun missingAlarmAndPermissionsExposeSystemActions() {
        val model = show(DashboardState())

        node(R.string.ui_no_alarm).assertExists()
        node(R.string.ui_no_start).assertExists()
        node(R.string.ui_device).assertDoesNotExist()
        node(R.string.ui_finish_setup).performScrollTo().performClick()
        node(R.string.ui_exact_needed).performScrollTo().assertExists()
        node(R.string.ui_exact_action).performScrollTo().performClick()
        node(R.string.ui_lan_needed).performScrollTo().assertExists()
        node(R.string.ui_lan_action).performScrollTo().performClick()

        compose.runOnIdle {
            assertEquals(1, model.exactRequests)
            assertEquals(1, model.lanRequests)
        }
        node(R.string.ui_hardware_test).assertDoesNotExist()
        node(R.string.ui_discover).performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun manualPairingAndPreviewRouteToDifferentActions() {
        val model = show(withAccess)

        node(R.string.ui_setup).performClick()
        val pair = compose.onNodeWithTag("pair")
        pair.performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("canvas-ip").performScrollTo().performTextInput(" 192.168.1.40 ")
        pair.performScrollTo().assertIsEnabled().performClick()
        node("Canvas Schlafzimmer").performScrollTo().assertExists()
        node(R.string.ui_firmware, "1.2.3").assertExists()

        node(R.string.ui_daily).performClick()
        node(R.string.ui_finish_setup).assertDoesNotExist()
        val preview = compose.onNodeWithTag("preview")
        preview.performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("preview-brightness")
            .assertTextContains(message(R.string.ui_brightness_value, 60))
        compose.runOnIdle { assertEquals(0, model.hardwareTests) }

        node(R.string.ui_setup).performClick()
        compose.onNodeWithTag("hardware-test").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(listOf("192.168.1.40"), model.pairedHosts)
            assertEquals(1, model.hardwareTests)
        }
    }

    @Test
    fun morningWindowUsesTheAlarmAndSettingsSnapToSupportedValues() {
        val model = show(withAccess.copy(controller = paired, nextAlarm = earlyAlarm, zone = zone))

        compose.onNodeWithTag("sync").performScrollTo().performClick().assertIsOn()
        compose.onNodeWithTag("morning-filter").performScrollTo().performClick().assertIsOn()
        node(R.string.ui_filtered_alarm).performScrollTo().assertExists()
        node(R.string.ui_no_start).assertExists()

        val alarm = Instant.parse("2026-12-10T03:10:00Z")
        val expected = Instant.parse("2026-12-10T02:40:00Z")
        compose.runOnIdle { model.reportAlarm(alarm) }
        val locale = context.resources.configuration.locales[0]
        node(alarm.atZone(zone).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)))
            .assertExists()
        node(formatted(expected)).assertExists()
        node(R.string.ui_filtered_alarm).assertDoesNotExist()

        setSlider("lead-minutes", 60f)
        setSlider("start-brightness", 20f)
        setSlider("target-brightness", 100f)
        compose.runOnIdle {
            assertEquals(60, model.state.value.settings.leadMinutes)
            assertEquals(20, model.state.value.settings.startBrightness)
            assertEquals(100, model.state.value.settings.targetBrightness)
        }
    }

    @Test
    fun unreachableCanvasOffersDiscoveryAndRejectedTokenOffersPairing() {
        val model = show(withAccess.copy(controller = paired, canvasFailure = CanvasFailure.UNREACHABLE))
        node(R.string.ui_setup).performClick()
        node(R.string.ui_error_unreachable).performScrollTo().assertExists()
        node(R.string.ui_rediscover).performScrollTo().performClick()
        node(R.string.ui_device_found, "Canvas Schlafzimmer", "192.168.1.41")
            .performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(1, model.searches)
            assertEquals("192.168.1.41", model.selectedHost)
            model.state.update { it.copy(canvasFailure = CanvasFailure.INVALID_TOKEN) }
        }

        node(R.string.ui_error_token).performScrollTo().assertExists()
        compose.onNodeWithTag("hardware-test").assertIsNotEnabled()
        val address = compose.onNodeWithTag("canvas-ip")
        address.performScrollTo().performTextClearance()
        address.performTextInput("192.168.1.41")
        compose.onNodeWithTag("pair").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("192.168.1.41"), model.pairedHosts) }
    }

    @Test
    fun invalidTokenDeliveryCanOpenThePairingForm() {
        val delivery = DeliveryResult(Occurrence(earlyAlarm, 1), DeliveryStatus.INVALID_TOKEN, now)
        show(withAccess.copy(controller = paired, lastDelivery = delivery))

        node(R.string.ui_setup).performClick()
        node(R.string.ui_last_result).performScrollTo().assertExists()
        node(R.string.ui_error_token).performScrollTo().assertExists()
        compose.onNodeWithTag("delivery-repair").performScrollTo().performClick()
        compose.onNodeWithTag("canvas-ip").performScrollTo().assertTextContains(paired.host)
    }

    @Test
    fun runningAndInterruptedDeliveriesHaveDifferentMessages() {
        val delivery = DeliveryResult(Occurrence(earlyAlarm, 1), DeliveryStatus.IN_PROGRESS, now)
        val model = show(withAccess.copy(controller = paired, lastDelivery = delivery))

        node(R.string.ui_setup).performClick()
        node(R.string.ui_outcome_in_progress).performScrollTo().assertExists()
        node(R.string.ui_outcome_unknown).assertDoesNotExist()
        compose.runOnIdle {
            model.state.update { it.copy(lastDelivery = delivery.copy(status = DeliveryStatus.OUTCOME_UNKNOWN)) }
        }
        node(R.string.ui_outcome_unknown).performScrollTo().assertExists()
        node(R.string.ui_outcome_in_progress).assertDoesNotExist()
    }

    private fun show(initial: DashboardState): TestDashboard {
        val model = TestDashboard(initial)
        compose.setContent { NanoLinkTheme { NanoLinkScreen(model) } }
        return model
    }

    private fun setSlider(tag: String, value: Float) {
        compose.onNodeWithTag(tag).performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) {
            it(value)
        }
    }

    private fun node(resource: Int, vararg args: Any) = node(message(resource, *args))

    private fun node(text: String) = compose.onNodeWithText(text)

    private fun message(resource: Int, vararg args: Any) = context.getString(resource, *args)

    private fun formatted(instant: Instant): String =
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(context.resources.configuration.locales[0])
            .format(instant.atZone(zone))

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private class TestDashboard(initial: DashboardState) : DashboardModel {
        override val state = MutableStateFlow(initial)
        val pairedHosts = mutableListOf<String>()
        var exactRequests = 0
        var lanRequests = 0
        var hardwareTests = 0
        var searches = 0
        var selectedHost: String? = null

        override fun updateSettings(update: (SyncSettings) -> SyncSettings) {
            state.update { previous ->
                val settings = update(previous.settings)
                previous.copy(
                    settings = settings,
                    plan = SunrisePlanner.plan(previous.nextAlarm, now, previous.zone, settings),
                )
            }
        }

        override fun pair(host: String) {
            pairedHosts += host
            state.update { it.copy(controller = paired.copy(host = host), canvasFailure = null) }
        }

        override fun discover() {
            searches++
            state.update {
                it.copy(discoveredControllers = listOf(DiscoveredController("192.168.1.41", paired.identity.name)))
            }
        }

        override fun selectDiscovered(controller: DiscoveredController) {
            selectedHost = controller.host
        }

        override fun testLight() { hardwareTests++ }
        override fun openExactAlarmAccess() { exactRequests++ }
        override fun requestLocalNetworkAccess() { lanRequests++ }

        fun reportAlarm(alarm: Instant) {
            state.update { it.copy(nextAlarm = alarm, plan = SunrisePlanner.plan(alarm, now, it.zone, it.settings)) }
        }
    }

    private companion object {
        val zone: ZoneId = ZoneId.of("Europe/Berlin")
        val now: Instant = Instant.parse("2026-12-09T20:00:00Z")
        val earlyAlarm: Instant = Instant.parse("2026-12-10T02:00:00Z")
        val withAccess = DashboardState(exactAlarmAccess = true, localNetworkAccess = true)
        val paired = PairedController(
            host = "192.168.1.40",
            identity = ControllerIdentity("fake-serial", "Canvas Schlafzimmer", "Canvas", "1.2.3"),
        )
    }
}
