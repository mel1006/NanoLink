package com.example.nanolink.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.nanolink.domain.AppStore
import com.example.nanolink.domain.ControllerCredentials
import com.example.nanolink.domain.ControllerIdentity
import com.example.nanolink.domain.DeliveryResult
import com.example.nanolink.domain.DeliveryStatus
import com.example.nanolink.domain.Occurrence
import com.example.nanolink.domain.PairedController
import com.example.nanolink.domain.StoredState
import com.example.nanolink.domain.SyncSettings
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.nanoLinkPreferences by preferencesDataStore(name = "nanolink")
private val currentProcessId = UUID.randomUUID().toString()

class DataStoreAppStore internal constructor(
    private val store: DataStore<Preferences>,
    private val processId: String = currentProcessId,
) : AppStore {
    constructor(context: Context) : this(context.applicationContext.nanoLinkPreferences)

    private val cipher = TokenCipher()

    override val state: Flow<StoredState> = store.data.map { preferences ->
        val claimedAlarms = preferences[Keys.claimedAlarms].orEmpty().mapTo(mutableSetOf(), Instant::parse)
        StoredState(preferences.settings(), preferences.controller(), preferences.delivery(), claimedAlarms)
    }

    override suspend fun updateSettings(update: (SyncSettings) -> SyncSettings) {
        store.edit { preferences ->
            val current = preferences.settings()
            val updated = update(current).copy(revision = current.revision)
            require(updated.leadMinutes in 5..60 && updated.leadMinutes % 5 == 0)
            require(updated.startBrightness in 1..20)
            require(updated.targetBrightness in 20..100 && updated.targetBrightness % 5 == 0)
            if (updated != current) {
                preferences[Keys.enabled] = updated.enabled
                preferences[Keys.morningOnly] = updated.morningOnly
                preferences[Keys.lead] = updated.leadMinutes
                preferences[Keys.start] = updated.startBrightness
                preferences[Keys.target] = updated.targetBrightness
                preferences[Keys.revision] = current.revision + 1
            }
        }
    }

    override suspend fun credentials(): ControllerCredentials? {
        val preferences = store.data.first()
        val controller = preferences.controller() ?: return null
        val encrypted = preferences[Keys.encryptedToken] ?: return null
        return withContext(Dispatchers.IO) {
            val token = runCatching { cipher.decrypt(encrypted) }.getOrNull()
            token?.let { ControllerCredentials(controller, it) }
        }
    }

    override suspend fun saveCredentials(credentials: ControllerCredentials) {
        val encrypted = withContext(Dispatchers.IO) { cipher.encrypt(credentials.token) }
        val controller = credentials.controller
        store.edit { preferences ->
            preferences[Keys.host] = controller.host
            preferences[Keys.port] = controller.port
            preferences[Keys.controllerId] = controller.identity.id
            preferences[Keys.controllerName] = controller.identity.name
            preferences[Keys.model] = controller.identity.model
            preferences[Keys.firmware] = controller.identity.firmware
            preferences[Keys.encryptedToken] = encrypted
            preferences[Keys.revision] = preferences.settings().revision + 1
        }
    }

    override suspend fun clearCredentials() {
        store.edit { preferences ->
            if (preferences[Keys.host] != null) {
                preferences.remove(Keys.host)
                preferences.remove(Keys.port)
                preferences.remove(Keys.controllerId)
                preferences.remove(Keys.controllerName)
                preferences.remove(Keys.model)
                preferences.remove(Keys.firmware)
                preferences.remove(Keys.encryptedToken)
                preferences[Keys.revision] = preferences.settings().revision + 1
            }
        }
    }

    override suspend fun claimDelivery(occurrence: Occurrence, now: Instant): Boolean {
        var claimed = false
        store.edit { preferences ->
            val settings = preferences.settings()
            val alarmKey = occurrence.alarmAt.toString()
            val claimedAlarms = preferences[Keys.claimedAlarms].orEmpty()
            if (settings.enabled && settings.revision == occurrence.revision &&
                now < occurrence.alarmAt && alarmKey !in claimedAlarms
            ) {
                preferences[Keys.claimedAlarms] = claimedAlarms + alarmKey
                preferences[Keys.alarmAt] = alarmKey
                preferences[Keys.deliveryRevision] = occurrence.revision
                preferences[Keys.deliveryStatus] = DeliveryStatus.IN_PROGRESS.name
                preferences[Keys.deliveryProcessId] = processId
                preferences[Keys.recordedAt] = now.toString()
                preferences[Keys.attemptedAt] = now.toString()
                claimed = true
            }
        }
        return claimed
    }

    override suspend fun finishDelivery(result: DeliveryResult) {
        store.edit { preferences ->
            val current = preferences.delivery()
            if (current?.occurrence == result.occurrence && current.status == DeliveryStatus.IN_PROGRESS) {
                preferences[Keys.deliveryStatus] = result.status.name
                preferences[Keys.recordedAt] = result.recordedAt.toString()
            }
        }
    }

    private fun Preferences.settings(): SyncSettings {
        val defaults = SyncSettings()
        return SyncSettings(
            enabled = this[Keys.enabled] ?: defaults.enabled,
            morningOnly = this[Keys.morningOnly] ?: defaults.morningOnly,
            leadMinutes = this[Keys.lead] ?: defaults.leadMinutes,
            startBrightness = this[Keys.start] ?: defaults.startBrightness,
            targetBrightness = this[Keys.target] ?: defaults.targetBrightness,
            revision = this[Keys.revision] ?: defaults.revision,
        )
    }

    private fun Preferences.controller(): PairedController? {
        val host = this[Keys.host] ?: return null
        return PairedController(
            host,
            ControllerIdentity(
                this[Keys.controllerId] ?: return null,
                this[Keys.controllerName] ?: return null,
                this[Keys.model] ?: return null,
                this[Keys.firmware] ?: return null,
            ),
            this[Keys.port] ?: 16021,
        )
    }

    private fun Preferences.delivery(): DeliveryResult? {
        val alarm = this[Keys.alarmAt] ?: return null
        val revision = this[Keys.deliveryRevision] ?: return null
        val storedStatus = this[Keys.deliveryStatus]?.let(DeliveryStatus::valueOf) ?: return null
        val recordedAt = this[Keys.recordedAt] ?: return null
        val status = if (storedStatus == DeliveryStatus.IN_PROGRESS && this[Keys.deliveryProcessId] != processId) {
            DeliveryStatus.OUTCOME_UNKNOWN
        } else {
            storedStatus
        }
        return DeliveryResult(
            Occurrence(Instant.parse(alarm), revision),
            status,
            Instant.parse(recordedAt),
            Instant.parse(this[Keys.attemptedAt] ?: recordedAt),
        )
    }

    private object Keys {
        val enabled = booleanPreferencesKey("sync_enabled")
        val morningOnly = booleanPreferencesKey("morning_only")
        val lead = intPreferencesKey("lead_minutes")
        val start = intPreferencesKey("start_brightness")
        val target = intPreferencesKey("target_brightness")
        val revision = longPreferencesKey("revision")
        val host = stringPreferencesKey("canvas_host")
        val port = intPreferencesKey("canvas_port")
        val controllerId = stringPreferencesKey("canvas_id")
        val controllerName = stringPreferencesKey("canvas_name")
        val model = stringPreferencesKey("canvas_model")
        val firmware = stringPreferencesKey("canvas_firmware")
        val encryptedToken = stringPreferencesKey("canvas_token_encrypted")
        val alarmAt = stringPreferencesKey("delivery_alarm")
        val deliveryRevision = longPreferencesKey("delivery_revision")
        val deliveryStatus = stringPreferencesKey("delivery_status")
        val deliveryProcessId = stringPreferencesKey("delivery_process_id")
        val recordedAt = stringPreferencesKey("delivery_recorded_at")
        val attemptedAt = stringPreferencesKey("delivery_attempted_at")
        val claimedAlarms = stringSetPreferencesKey("claimed_alarms")
    }
}
