package com.example.nanolink.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.nanolink.domain.ControllerCredentials
import com.example.nanolink.domain.ControllerIdentity
import com.example.nanolink.domain.DeliveryResult
import com.example.nanolink.domain.DeliveryStatus
import com.example.nanolink.domain.Occurrence
import com.example.nanolink.domain.PairedController
import java.io.File
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DataStoreAppStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dataFile = File(context.cacheDir, "${UUID.randomUUID()}.preferences_pb")

    @Test
    fun encryptedCredentialsAndClaimPersistAcrossStoreRecreation() = runBlocking {
        val controller = PairedController("192.168.1.30", ControllerIdentity("a123", "Canvas", "NL29", "11.1.1"))
        val credentials = ControllerCredentials(controller, "dummy-token-${UUID.randomUUID()}")
        val now = Instant.parse("2026-12-09T05:30:00Z")
        val alarm = now.plusSeconds(1800)
        val first = newStore()
        try {
            first.store.updateSettings { it.copy(enabled = true) }
            first.store.saveCredentials(credentials)
            val snapshot = first.store.state.first()
            assertEquals(2L, snapshot.settings.revision)
            assertFalse(dataFile.readBytes().decodeToString().contains(credentials.token))

            val occurrence = Occurrence(alarm, snapshot.settings.revision)
            val results = List(4) { async { first.store.claimDelivery(occurrence, now) } }.awaitAll()
            assertEquals(1, results.count { it })
            first.store.finishDelivery(DeliveryResult(occurrence, DeliveryStatus.SUCCEEDED, now.plusSeconds(1)))
        } finally {
            first.job.cancelAndJoin()
        }

        val reopened = newStore("next-process")
        try {
            assertEquals(credentials, reopened.store.credentials())
            val state = reopened.store.state.first()
            assertEquals(DeliveryStatus.SUCCEEDED, state.delivery?.status)
            assertEquals(now, state.delivery?.attemptedAt)
            assertTrue(alarm in state.claimedAlarmTimes)

            reopened.store.updateSettings { it.copy(leadMinutes = 20) }
            val revision = reopened.store.state.first().settings.revision
            assertFalse(reopened.store.claimDelivery(Occurrence(alarm, revision), now))
            assertFalse(reopened.store.claimDelivery(Occurrence(alarm.plusSeconds(600), revision - 1), now))
            assertTrue(reopened.store.claimDelivery(Occurrence(alarm.plusSeconds(600), revision), now))

            reopened.store.clearCredentials()
            assertNull(reopened.store.credentials())
            assertEquals(revision + 1, reopened.store.state.first().settings.revision)
        } finally {
            reopened.job.cancelAndJoin()
            dataFile.delete()
        }
        Unit
    }

    @Test
    fun unfinishedClaimIsRunningOnlyInItsOriginalProcess() = runBlocking {
        val now = Instant.parse("2026-12-09T05:30:00Z")
        val first = newStore()
        val occurrence = try {
            first.store.updateSettings { it.copy(enabled = true) }
            val wake = Occurrence(now.plusSeconds(1800), first.store.state.first().settings.revision)
            assertTrue(first.store.claimDelivery(wake, now))
            wake
        } finally {
            first.job.cancelAndJoin()
        }

        val sameProcess = newStore()
        try {
            assertEquals(DeliveryStatus.IN_PROGRESS, sameProcess.store.state.first().delivery?.status)
        } finally {
            sameProcess.job.cancelAndJoin()
        }

        val restarted = newStore("next-process")
        try {
            val state = restarted.store.state.first()
            assertEquals(DeliveryResult(occurrence, DeliveryStatus.OUTCOME_UNKNOWN, now), state.delivery)
            assertTrue(occurrence.alarmAt in state.claimedAlarmTimes)
            assertFalse(restarted.store.claimDelivery(occurrence, now))
            restarted.store.finishDelivery(DeliveryResult(occurrence, DeliveryStatus.SUCCEEDED, now))
            assertEquals(DeliveryStatus.OUTCOME_UNKNOWN, restarted.store.state.first().delivery?.status)
        } finally {
            restarted.job.cancelAndJoin()
            dataFile.delete()
        }
        Unit
    }

    @Test
    fun unfinishedClaimFromOlderDataHasUnknownOutcome() = runBlocking {
        val now = Instant.parse("2026-12-09T05:30:00Z")
        val job = Job()
        val prefs = PreferenceDataStoreFactory.create(scope = CoroutineScope(job + Dispatchers.IO)) { dataFile }
        try {
            val store = DataStoreAppStore(prefs)
            store.updateSettings { it.copy(enabled = true) }
            val occurrence = Occurrence(now.plusSeconds(1800), store.state.first().settings.revision)
            assertTrue(store.claimDelivery(occurrence, now))
            prefs.edit { it.remove(stringPreferencesKey("delivery_process_id")) }

            assertEquals(DeliveryStatus.OUTCOME_UNKNOWN, store.state.first().delivery?.status)
            assertFalse(store.claimDelivery(occurrence, now))
        } finally {
            job.cancelAndJoin()
            dataFile.delete()
        }
        Unit
    }

    private fun newStore(processId: String = "current-test-process"): OpenStore {
        val job = Job()
        val prefs = PreferenceDataStoreFactory.create(scope = CoroutineScope(job + Dispatchers.IO)) { dataFile }
        return OpenStore(job, DataStoreAppStore(prefs, processId))
    }

    private data class OpenStore(val job: Job, val store: DataStoreAppStore)
}
