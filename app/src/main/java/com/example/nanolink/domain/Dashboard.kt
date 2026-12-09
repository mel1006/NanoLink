package com.example.nanolink.domain

import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.StateFlow

data class DashboardState(
    val settings: SyncSettings = SyncSettings(),
    val controller: PairedController? = null,
    val nextAlarm: Instant? = null,
    val plan: PlanResult = PlanResult(PlanStatus.DISABLED),
    val lastDelivery: DeliveryResult? = null,
    val exactAlarmAccess: Boolean = false,
    val localNetworkAccess: Boolean = false,
    val discoveredControllers: List<DiscoveredController> = emptyList(),
    val canvasFailure: CanvasFailure? = null,
    val busy: Boolean = false,
    val discovering: Boolean = false,
    val zone: ZoneId = ZoneId.systemDefault(),
)

interface DashboardActions {
    fun updateSettings(update: (SyncSettings) -> SyncSettings)
    fun pair(host: String)
    fun discover()
    fun selectDiscovered(controller: DiscoveredController)
    fun testLight()
    fun openExactAlarmAccess()
    fun requestLocalNetworkAccess()
}

interface DashboardModel : DashboardActions {
    val state: StateFlow<DashboardState>
}
