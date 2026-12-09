package com.example.nanolink.sync

import com.example.nanolink.domain.AlarmSource
import com.example.nanolink.domain.AppStore
import com.example.nanolink.domain.CanvasController
import com.example.nanolink.domain.CanvasFailure
import com.example.nanolink.domain.CanvasResult
import com.example.nanolink.domain.ControllerCredentials
import com.example.nanolink.domain.DeliveryResult
import com.example.nanolink.domain.DeliveryStatus
import com.example.nanolink.domain.Occurrence
import com.example.nanolink.domain.PlannedStart
import com.example.nanolink.domain.StoredState
import com.example.nanolink.domain.SunrisePlanner
import com.example.nanolink.domain.SyncSettings
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal interface StartScheduler {
    fun hasAccess(): Boolean
    fun schedule(start: PlannedStart, now: Instant)
    fun cancel()
}

internal class AlarmSync(
    private val store: AppStore,
    private val alarmSource: AlarmSource,
    private val canvas: CanvasController,
    private val scheduler: StartScheduler,
    private val updatePeriodicWork: suspend (enabled: Boolean) -> Unit,
    private val clock: Clock,
    private val zone: () -> ZoneId,
) {
    private val mutex = Mutex()

    suspend fun reconcile() = mutex.withLock { reconcileLocked() }

    suspend fun updateSettings(update: (SyncSettings) -> SyncSettings) = mutex.withLock {
        store.updateSettings(update)
        reconcileLocked()
    }

    suspend fun deliver(occurrence: Occurrence) = mutex.withLock {
        val state = store.state.first()
        val now = clock.instant()
        val start = plan(state, now)
        if (start?.occurrence == occurrence && start.startAt <= now &&
            !state.hasClaim(occurrence) && scheduler.hasAccess()
        ) {
            deliverCurrent(occurrence)
        }
        reconcileLocked()
    }

    private suspend fun deliverCurrent(occurrence: Occurrence) {
        val credentials = store.credentials()
        val state = store.state.first()
        val now = clock.instant()
        val start = plan(state, now) ?: return
        if (start.occurrence != occurrence || start.startAt > now || !scheduler.hasAccess()) return
        currentCoroutineContext().ensureActive()
        if (!withContext(NonCancellable) { store.claimDelivery(occurrence, now) }) return

        var status = DeliveryStatus.OUTCOME_UNKNOWN
        try {
            currentCoroutineContext().ensureActive()
            status = sendFade(occurrence, credentials)
        } finally {
            withContext(NonCancellable) {
                store.finishDelivery(DeliveryResult(occurrence, status, clock.instant()))
            }
        }
    }

    private suspend fun sendFade(
        occurrence: Occurrence,
        credentials: ControllerCredentials?,
    ): DeliveryStatus {
        val latest = store.state.first()
        val commandAt = clock.instant()
        val command = plan(latest, commandAt)
        return when {
            command?.occurrence != occurrence || command.startAt > commandAt -> DeliveryStatus.FAILED
            latest.delivery?.occurrence != occurrence ||
                latest.delivery.status != DeliveryStatus.IN_PROGRESS || !scheduler.hasAccess() ->
                DeliveryStatus.FAILED
            credentials == null || latest.controller != credentials.controller -> DeliveryStatus.NO_CONTROLLER
            else -> {
                val remaining = Duration.between(commandAt, occurrence.alarmAt)
                val budgetMillis = minOf(5_500L, remaining.toMillis())
                val result = withTimeoutOrNull(budgetMillis) {
                    canvas.fade(credentials, command.startBrightness, command.targetBrightness, remaining)
                }
                when (result) {
                    is CanvasResult.Success -> DeliveryStatus.SUCCEEDED
                    is CanvasResult.Failure -> when (result.reason) {
                        CanvasFailure.LAN_PERMISSION_REQUIRED -> DeliveryStatus.LAN_PERMISSION_REQUIRED
                        CanvasFailure.UNREACHABLE -> DeliveryStatus.UNREACHABLE
                        CanvasFailure.INVALID_TOKEN -> DeliveryStatus.INVALID_TOKEN
                        else -> DeliveryStatus.FAILED
                    }
                    null -> DeliveryStatus.UNREACHABLE
                }
            }
        }
    }

    private suspend fun reconcileLocked() {
        val state = store.state.first()
        val now = clock.instant()
        val start = plan(state, now)
        if (start == null || state.hasClaim(start.occurrence) || !scheduler.hasAccess()) {
            scheduler.cancel()
        } else {
            scheduler.schedule(start, now)
        }
        updatePeriodicWork(state.settings.enabled)
    }

    private fun plan(state: StoredState, now: Instant): PlannedStart? =
        SunrisePlanner.plan(alarmSource.nextAlarm(), now, zone(), state.settings).start

    private fun StoredState.hasClaim(occurrence: Occurrence): Boolean =
        occurrence.alarmAt in claimedAlarmTimes || delivery?.occurrence?.alarmAt == occurrence.alarmAt
}
