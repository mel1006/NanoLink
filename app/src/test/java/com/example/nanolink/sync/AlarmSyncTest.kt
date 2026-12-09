package com.example.nanolink.sync

import com.example.nanolink.canvas.NanoleafCanvasControllerTest.SimulatedCanvas
import com.example.nanolink.domain.AlarmSource
import com.example.nanolink.domain.AppStore
import com.example.nanolink.domain.CanvasController
import com.example.nanolink.domain.CanvasFailure
import com.example.nanolink.domain.CanvasResult
import com.example.nanolink.domain.ControllerCredentials
import com.example.nanolink.domain.ControllerIdentity
import com.example.nanolink.domain.DeliveryResult
import com.example.nanolink.domain.DeliveryStatus
import com.example.nanolink.domain.DiscoveredController
import com.example.nanolink.domain.Occurrence
import com.example.nanolink.domain.PairedController
import com.example.nanolink.domain.PlannedStart
import com.example.nanolink.domain.StoredState
import com.example.nanolink.domain.SyncSettings
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmSyncTest {
    private val clock = AdjustableClock()
    private var alarm: Instant? = at("07:00")
    private var zone: ZoneId = ZoneOffset.UTC
    private var periodic = false
    private val canvas = CountingCanvas()
    private var store = MemoryStore()
    private var scheduler = RecordingScheduler()
    private var sync = newSync()

    @Test
    fun regularStartAndConcurrentDuplicatesSendOneFade() = runBlocking {
        val start = reconcile()
        assertEquals(at("06:30"), start.startAt)
        assertTrue(periodic)
        clock.now = start.startAt

        List(3) { async { sync.deliver(start.occurrence) } }.awaitAll()
        sync.reconcile()

        assertEquals(listOf(Fade(1, 60, Duration.ofMinutes(30))), canvas.fades)
        assertEquals(DeliveryStatus.SUCCEEDED, store.state.value.delivery?.status)
        assertNull(scheduler.pending)
    }

    @Test
    fun movedAlarmRejectsQueuedDeliveryAndReplansForNewAlarm() = runBlocking {
        val old = reconcile()
        clock.now = old.startAt
        alarm = at("07:30")

        sync.deliver(old.occurrence)

        assertTrue(canvas.fades.isEmpty())
        val replacement = checkNotNull(scheduler.pending)
        assertEquals(at("07:00"), replacement.startAt)
        clock.now = replacement.startAt
        sync.deliver(replacement.occurrence)
        assertEquals(1, canvas.fades.size)
    }

    @Test
    fun alarmChangeSuppressesOldHttpCommandsAndSendsOneNewFadeWithRemainingTime() = runBlocking {
        val simulator = SimulatedCanvas()
        try {
            val controller = simulator.controller()
            val paired = controller.pair(credentials.controller.host)
            check(paired is CanvasResult.Success)
            store = MemoryStore(pairedCredentials = paired.value)
            sync = newSync(controller)
            simulator.requests.clear()

            val old = reconcile()
            alarm = at("07:30")
            clock.now = old.startAt
            sync.deliver(old.occurrence)
            assertTrue(simulator.requests.isEmpty())

            val replacement = checkNotNull(scheduler.pending)
            assertEquals(at("07:00"), replacement.startAt)
            clock.now = at("07:05")
            sync.deliver(replacement.occurrence)
            sync.deliver(old.occurrence)
            sync.deliver(replacement.occurrence)

            assertEquals(
                listOf(
                    """{"brightness":{"value":1}}""",
                    """{"ct":{"value":2700}}""",
                    """{"on":{"value":true}}""",
                    """{"brightness":{"value":60,"duration":1500}}""",
                ),
                simulator.stateCommands(),
            )
            assertEquals(DeliveryStatus.SUCCEEDED, store.state.value.delivery?.status)
        } finally {
            simulator.close()
        }
    }

    @Test
    fun settingsRevisionInvalidatesQueuedDelivery() = runBlocking {
        val old = reconcile()
        clock.now = old.startAt
        sync.updateSettings { it.copy(leadMinutes = 20, targetBrightness = 85) }

        sync.deliver(old.occurrence)

        assertTrue(canvas.fades.isEmpty())
        val replacement = checkNotNull(scheduler.pending)
        assertEquals(at("06:40"), replacement.startAt)
        clock.now = replacement.startAt
        sync.deliver(replacement.occurrence)
        assertEquals(listOf(Fade(1, 85, Duration.ofMinutes(20))), canvas.fades)
    }

    @Test
    fun disabledSyncCancelsStartAndPeriodicWorkAndRejectsQueuedDelivery() = runBlocking {
        val start = reconcile()
        clock.now = start.startAt
        sync.updateSettings { it.copy(enabled = false) }
        sync.deliver(start.occurrence)

        assertFalse(periodic)
        assertNull(scheduler.pending)
        assertTrue(canvas.fades.isEmpty())
    }

    @Test
    fun deletedAlarmCancelsStartAndRejectsQueuedDelivery() = runBlocking {
        val start = reconcile()
        clock.now = start.startAt
        alarm = null
        sync.deliver(start.occurrence)

        assertTrue(periodic)
        assertNull(scheduler.pending)
        assertTrue(canvas.fades.isEmpty())
    }

    @Test
    fun lateDeliveryUsesTheTimeRemainingWhenTheReceiverRuns() = runBlocking {
        val start = reconcile()
        clock.now = at("06:50")
        sync.deliver(start.occurrence)
        sync.deliver(start.occurrence)

        assertEquals(listOf(Fade(1, 60, Duration.ofMinutes(10))), canvas.fades)
    }

    @Test
    fun reconciliationAfterNominalStartSchedulesImmediately() = runBlocking {
        clock.now = at("06:50")
        val start = reconcile()
        assertEquals(clock.now, start.startAt)
        sync.deliver(start.occurrence)

        assertEquals(listOf(Fade(1, 60, Duration.ofMinutes(10))), canvas.fades)
    }

    @Test
    fun deliveryAtOrAfterTheAlarmCannotStartTheLight() = runBlocking {
        val start = reconcile()
        for (now in listOf(at("07:00"), at("07:01"))) {
            clock.now = now
            sync.deliver(start.occurrence)
            assertNull(scheduler.pending)
        }

        assertTrue(canvas.fades.isEmpty())
        assertNull(store.state.value.delivery)
    }

    @Test
    fun timeMovingBackwardPreventsAnEarlyLightCommand() = runBlocking {
        val start = reconcile()
        clock.now = at("06:25")
        sync.deliver(start.occurrence)

        assertTrue(canvas.fades.isEmpty())
        assertEquals(at("06:30"), scheduler.pending?.startAt)
    }

    @Test
    fun zoneChangeReappliesTheMorningFilterAtDelivery() = runBlocking {
        sync.updateSettings { it.copy(morningOnly = true) }
        val start = reconcile()
        clock.now = start.startAt
        zone = ZoneOffset.ofHours(-4)
        sync.deliver(start.occurrence)

        assertTrue(canvas.fades.isEmpty())
        assertNull(scheduler.pending)
    }

    @Test
    fun restartKeepsCompletedDeliveryAcrossSettingsRevisions() = runBlocking {
        val start = reconcile()
        clock.now = start.startAt
        sync.deliver(start.occurrence)
        restart()
        sync.updateSettings { it.copy(targetBrightness = 80) }
        sync.deliver(start.occurrence)

        assertEquals(1, canvas.fades.size)
        assertNull(scheduler.pending)
        assertEquals(DeliveryStatus.SUCCEEDED, store.state.value.delivery?.status)
    }

    @Test
    fun restartKeepsClaimWithUnknownCommandOutcome() = runBlocking {
        val start = reconcile()
        clock.now = start.startAt
        assertTrue(store.claimDelivery(start.occurrence, clock.now))
        restart()
        sync.reconcile()
        sync.deliver(start.occurrence)

        assertTrue(canvas.fades.isEmpty())
        assertNull(scheduler.pending)
        assertEquals(DeliveryStatus.OUTCOME_UNKNOWN, store.state.value.delivery?.status)
    }

    @Test
    fun cancelledDeliveryClosesRunningAttemptAndPreventsDuplicateFade() = runBlocking {
        val commandStarted = CompletableDeferred<Unit>()
        canvas.beforeResponse = {
            commandStarted.complete(Unit)
            awaitCancellation()
        }
        val start = reconcile()
        clock.now = start.startAt

        val delivery = launch { sync.deliver(start.occurrence) }
        try {
            withTimeout(1_000) { commandStarted.await() }
            assertEquals(DeliveryStatus.IN_PROGRESS, store.state.value.delivery?.status)
        } finally {
            delivery.cancelAndJoin()
        }

        assertEquals(DeliveryStatus.OUTCOME_UNKNOWN, store.state.value.delivery?.status)
        sync.deliver(start.occurrence)
        assertEquals(1, canvas.fades.size)
        assertNull(scheduler.pending)
    }

    @Test
    fun restartKeepsPendingOccurrenceEligibleForFirstDelivery() = runBlocking {
        val start = reconcile()
        restart()
        clock.now = start.startAt
        sync.deliver(start.occurrence)

        assertEquals(1, canvas.fades.size)
        assertEquals(DeliveryStatus.SUCCEEDED, store.state.value.delivery?.status)
    }

    @Test
    fun earlierAlarmAfterProcessRestartReplacesStaleDeliveryWithShorterFade() = runBlocking {
        val old = reconcile()
        restart()
        alarm = at("06:45")
        clock.now = old.startAt
        sync.deliver(old.occurrence)

        assertTrue(canvas.fades.isEmpty())
        val replacement = checkNotNull(scheduler.pending)
        assertEquals(clock.now, replacement.startAt)
        sync.deliver(replacement.occurrence)
        assertEquals(listOf(Fade(1, 60, Duration.ofMinutes(15))), canvas.fades)
    }

    @Test
    fun olderClaimStillPreventsSchedulingIfAnotherAlarmWasClaimedSince() = runBlocking {
        val first = reconcile()
        clock.now = first.startAt
        sync.deliver(first.occurrence)
        alarm = at("07:10")
        clock.now = at("06:45")
        val second = reconcile()
        sync.deliver(second.occurrence)
        restart()
        alarm = first.occurrence.alarmAt
        sync.reconcile()
        sync.deliver(first.occurrence)

        assertEquals(2, canvas.fades.size)
        assertNull(scheduler.pending)
    }

    @Test
    fun grantRestoresSchedulingAndRevocationPreventsQueuedDelivery() = runBlocking {
        scheduler.access = false
        sync.reconcile()
        assertNull(scheduler.pending)
        assertTrue(periodic)
        scheduler.access = true
        val start = reconcile()
        scheduler.access = false
        clock.now = start.startAt
        sync.deliver(start.occurrence)

        assertTrue(canvas.fades.isEmpty())
        assertNull(scheduler.pending)
    }

    @Test
    fun failureIsRecordedAndNoSecondAttemptIsMade() = runBlocking {
        canvas.result = CanvasResult.Failure(CanvasFailure.INVALID_TOKEN)
        val start = reconcile()
        clock.now = start.startAt
        sync.deliver(start.occurrence)
        sync.deliver(start.occurrence)

        assertEquals(1, canvas.fades.size)
        assertEquals(DeliveryStatus.INVALID_TOKEN, store.state.value.delivery?.status)
        assertNull(scheduler.pending)
    }

    private suspend fun reconcile(): PlannedStart {
        sync.reconcile()
        return checkNotNull(scheduler.pending)
    }

    private fun restart() {
        val state = store.state.value
        val delivery = state.delivery
        val restored = if (delivery?.status == DeliveryStatus.IN_PROGRESS) {
            state.copy(delivery = delivery.copy(status = DeliveryStatus.OUTCOME_UNKNOWN))
        } else {
            state
        }
        store = MemoryStore(initial = restored)
        scheduler = RecordingScheduler()
        sync = newSync()
    }

    private fun newSync(controller: CanvasController = canvas) = AlarmSync(
        store, AlarmSource { alarm }, controller, scheduler, { periodic = it }, clock, { zone },
    )

    private class AdjustableClock : Clock() {
        var now = at("06:00")
        override fun instant() = now
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = fixed(now, zone)
    }

    private class RecordingScheduler : StartScheduler {
        var access = true
        var pending: PlannedStart? = null
        override fun hasAccess() = access
        override fun schedule(start: PlannedStart, now: Instant) {
            pending = start
        }
        override fun cancel() {
            pending = null
        }
    }

    private class MemoryStore(
        private val pairedCredentials: ControllerCredentials = credentials,
        initial: StoredState = StoredState(SyncSettings(enabled = true), pairedCredentials.controller),
    ) : AppStore {
        override val state = MutableStateFlow(initial)
        override suspend fun updateSettings(update: (SyncSettings) -> SyncSettings) {
            val current = state.value
            state.value = current.copy(
                settings = update(current.settings).copy(revision = current.settings.revision + 1),
            )
        }

        override suspend fun credentials() = pairedCredentials
        override suspend fun saveCredentials(credentials: ControllerCredentials): Unit = error("Unused")
        override suspend fun clearCredentials(): Unit = error("Unused")

        override suspend fun claimDelivery(occurrence: Occurrence, now: Instant): Boolean {
            val current = state.value
            if (!current.settings.enabled || occurrence.revision != current.settings.revision ||
                now >= occurrence.alarmAt || occurrence.alarmAt in current.claimedAlarmTimes
            ) {
                return false
            }
            state.value = current.copy(
                delivery = DeliveryResult(occurrence, DeliveryStatus.IN_PROGRESS, now),
                claimedAlarmTimes = current.claimedAlarmTimes + occurrence.alarmAt,
            )
            return true
        }

        override suspend fun finishDelivery(result: DeliveryResult) {
            val current = state.value
            if (current.delivery?.occurrence == result.occurrence &&
                current.delivery.status == DeliveryStatus.IN_PROGRESS
            ) {
                state.value = current.copy(delivery = result)
            }
        }
    }

    private data class Fade(val from: Int, val to: Int, val duration: Duration)

    private class CountingCanvas : CanvasController {
        val fades = mutableListOf<Fade>()
        var result: CanvasResult<Unit> = CanvasResult.Success(Unit)
        var beforeResponse: suspend () -> Unit = { yield() }
        override suspend fun fade(
            credentials: ControllerCredentials,
            startBrightness: Int,
            targetBrightness: Int,
            duration: Duration,
        ): CanvasResult<Unit> {
            fades.add(Fade(startBrightness, targetBrightness, duration))
            beforeResponse()
            return result
        }

        override suspend fun pair(host: String): CanvasResult<ControllerCredentials> = error("Unused")
        override suspend fun identify(
            credentials: ControllerCredentials,
            host: String,
        ): CanvasResult<ControllerIdentity> = error("Unused")
        override suspend fun testLight(credentials: ControllerCredentials): CanvasResult<Unit> =
            error("Unused")
        override fun discover() = emptyFlow<List<DiscoveredController>>()
    }

    private companion object {
        val credentials = ControllerCredentials(
            PairedController("192.168.1.25", ControllerIdentity("canvas", "Canvas", "NL29", "test")),
            "fake-token",
        )

        fun at(time: String): Instant = Instant.parse("2026-12-09T${time}:00Z")
    }
}
