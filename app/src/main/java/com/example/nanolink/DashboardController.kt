package com.example.nanolink

import com.example.nanolink.domain.AlarmSource
import com.example.nanolink.domain.AppStore
import com.example.nanolink.domain.CanvasController
import com.example.nanolink.domain.CanvasFailure
import com.example.nanolink.domain.CanvasResult
import com.example.nanolink.domain.DashboardState
import com.example.nanolink.domain.DiscoveredController
import com.example.nanolink.domain.PlanResult
import com.example.nanolink.domain.StoredState
import com.example.nanolink.domain.SunrisePlanner
import com.example.nanolink.domain.SyncSettings
import com.example.nanolink.sync.AndroidAlarmSync
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.ProviderException
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal class DashboardController(
    private val store: AppStore,
    private val alarms: AlarmSource,
    private val canvas: CanvasController,
    private val alarmSync: AndroidAlarmSync,
    private val lanAccess: () -> Boolean,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(DashboardState())
    val state = mutableState.asStateFlow()
    private var stored = StoredState()

    init {
        scope.launch {
            store.state
                .catch { error ->
                    if (error !is IOException) throw error
                    showFailure(CanvasFailure.UNKNOWN)
                }
                .collect {
                    stored = it
                    refresh()
                }
        }
        refresh()
    }

    fun refresh() {
        val alarm = alarms.nextAlarm()
        val zone = ZoneId.systemDefault()
        val scheduled = SunrisePlanner.plan(alarm, Instant.now(), zone, stored.settings)
        val start = scheduled.start
        val delivery = stored.delivery
        val displayPlan = if (start != null && delivery != null && delivery.occurrence.alarmAt == alarm) {
            PlanResult(
                scheduled.status,
                start.copy(
                    startAt = delivery.attemptedAt,
                    duration = Duration.between(delivery.attemptedAt, start.occurrence.alarmAt)
                        .coerceAtLeast(Duration.ZERO),
                ),
            )
        } else {
            scheduled
        }
        val localNetworkAccess = lanAccess()
        mutableState.update {
            it.copy(
                settings = stored.settings,
                controller = stored.controller,
                nextAlarm = alarm,
                plan = displayPlan,
                lastDelivery = delivery,
                exactAlarmAccess = alarmSync.hasExactAlarmAccess(),
                localNetworkAccess = localNetworkAccess,
                canvasFailure = it.canvasFailure.takeUnless {
                    localNetworkAccess && it == CanvasFailure.LAN_PERMISSION_REQUIRED
                },
                zone = zone,
            )
        }
    }

    fun updateSettings(update: (SyncSettings) -> SyncSettings) {
        scope.launch {
            try {
                alarmSync.updateSettings(update)
                refresh()
            } catch (_: IOException) {
                showFailure(CanvasFailure.UNKNOWN)
            }
        }
    }

    fun pair(host: String) = runCanvasAction {
        pairController(host)
    }

    fun selectDiscovered(controller: DiscoveredController) = runCanvasAction {
        val current = store.state.first().controller
        if (current?.host == controller.host && current.port == controller.port) {
            val credentials = store.credentials()
            if (credentials == null) {
                pairController(controller.host)
            } else {
                val identified = canvas.identify(credentials, controller.host)
                when (identified) {
                    is CanvasResult.Success ->
                        if (identified.value.id != current.identity.id) showFailure(CanvasFailure.IDENTITY_MISMATCH)
                    is CanvasResult.Failure -> showFailure(identified.reason)
                }
            }
        } else {
            // A new address must prove its identity with a newly issued token.
            pairController(controller.host, expectedId = current?.identity?.id)
        }
    }

    fun testLight() = runCanvasAction {
        val credentials = store.credentials()
        if (credentials == null) {
            showFailure(CanvasFailure.INVALID_TOKEN)
        } else {
            val result = canvas.testLight(credentials)
            if (result is CanvasResult.Failure) showFailure(result.reason)
        }
    }

    fun discover() {
        if (state.value.discovering || !checkLanAccess()) return
        scope.launch {
            mutableState.update { it.copy(discovering = true, discoveredControllers = emptyList(), canvasFailure = null) }
            try {
                withTimeoutOrNull(12_000) {
                    canvas.discover().collect { found ->
                        mutableState.update { it.copy(discoveredControllers = found) }
                    }
                }
            } catch (_: SecurityException) {
                showFailure(CanvasFailure.LAN_PERMISSION_REQUIRED)
            } catch (_: IOException) {
                showFailure(CanvasFailure.UNREACHABLE)
            } finally {
                mutableState.update { it.copy(discovering = false) }
            }
        }
    }

    private suspend fun pairController(host: String, expectedId: String? = null) {
        when (val result = canvas.pair(host)) {
            is CanvasResult.Failure -> showFailure(result.reason)
            is CanvasResult.Success -> {
                if (expectedId != null && result.value.controller.identity.id != expectedId) {
                    showFailure(CanvasFailure.IDENTITY_MISMATCH)
                } else {
                    store.saveCredentials(result.value)
                    alarmSync.requestReconcile()
                }
            }
        }
    }

    private fun runCanvasAction(action: suspend () -> Unit) {
        if (state.value.busy || !checkLanAccess()) return
        scope.launch {
            mutableState.update { it.copy(busy = true, canvasFailure = null) }
            try {
                action()
            } catch (_: IOException) {
                showFailure(CanvasFailure.UNKNOWN)
            } catch (_: GeneralSecurityException) {
                showFailure(CanvasFailure.UNKNOWN)
            } catch (_: ProviderException) {
                showFailure(CanvasFailure.UNKNOWN)
            } finally {
                mutableState.update { it.copy(busy = false) }
            }
        }
    }

    private fun checkLanAccess(): Boolean {
        if (lanAccess()) return true
        refresh()
        showFailure(CanvasFailure.LAN_PERMISSION_REQUIRED)
        return false
    }

    private fun showFailure(reason: CanvasFailure) {
        mutableState.update { it.copy(canvasFailure = reason) }
    }
}
