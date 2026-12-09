package com.example.nanolink.domain

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow

data class StoredState(
    val settings: SyncSettings = SyncSettings(),
    val controller: PairedController? = null,
    val delivery: DeliveryResult? = null,
    val claimedAlarmTimes: Set<Instant> = emptySet(),
)

interface AppStore {
    val state: Flow<StoredState>
    suspend fun updateSettings(update: (SyncSettings) -> SyncSettings)
    suspend fun credentials(): ControllerCredentials?
    suspend fun saveCredentials(credentials: ControllerCredentials)
    suspend fun clearCredentials()

    /** Claim atomically if the revision is current, sync is enabled and no prior command claim covers this alarm. */
    suspend fun claimDelivery(occurrence: Occurrence, now: Instant): Boolean

    /** Replace the in-progress record only when the current process claimed this occurrence. */
    suspend fun finishDelivery(result: DeliveryResult)
}

fun interface AlarmSource {
    fun nextAlarm(): Instant?
}

interface CanvasController {
    suspend fun pair(host: String): CanvasResult<ControllerCredentials>
    suspend fun identify(credentials: ControllerCredentials, host: String): CanvasResult<ControllerIdentity>
    suspend fun testLight(credentials: ControllerCredentials): CanvasResult<Unit>
    suspend fun fade(
        credentials: ControllerCredentials,
        startBrightness: Int,
        targetBrightness: Int,
        duration: Duration,
    ): CanvasResult<Unit>
    fun discover(): Flow<List<DiscoveredController>>
}
