package com.example.nanolink.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.nanolink.NanoLinkApplication
import com.example.nanolink.data.DataStoreAppStore
import com.example.nanolink.domain.DeliveryStatus
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AlarmDeliveryInstrumentedTest {
    @Test
    fun alarmClockChangeReachesPersistedDeliveryThroughAndroid() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation()
            .targetContext.applicationContext as NanoLinkApplication
        val sync = context.alarmSync
        val alarmSource = AndroidAlarmSource(context)
        val store = DataStoreAppStore(context)
        val initial = store.state.first()
        assumeTrue("Requires exact alarm access", sync.hasExactAlarmAccess())
        assumeTrue("Requires an unpaired test installation", initial.controller == null)
        assumeTrue("Requires a test user with no other clock alarm", alarmSource.nextAlarm() == null)

        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val wakeAt = Instant.ofEpochMilli(
            Instant.now().plus(Duration.ofMinutes(4)).toEpochMilli(),
        )
        val clockOperation = PendingIntent.getBroadcast(
            context,
            37,
            Intent(context, SunriseStartReceiver::class.java)
                .setAction("com.example.nanolink.test.CLOCK_ALARM"),
            PendingIntent.FLAG_IMMUTABLE,
        )

        try {
            sync.updateSettings { it.copy(enabled = true, morningOnly = false, leadMinutes = 5) }
            // Simulate a clock app publishing an alarm after NanoLink has finished planning.
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(wakeAt.toEpochMilli(), clockOperation),
                clockOperation,
            )
            val delivered = withTimeout(20_000) {
                store.state.first {
                    it.delivery?.occurrence?.alarmAt == wakeAt &&
                        it.delivery.status != DeliveryStatus.IN_PROGRESS
                }
            }

            assertEquals(wakeAt, alarmSource.nextAlarm())
            assertEquals(DeliveryStatus.NO_CONTROLLER, delivered.delivery?.status)
            assertEquals(delivered.settings.revision, delivered.delivery?.occurrence?.revision)
            assertTrue(wakeAt in delivered.claimedAlarmTimes)
        } finally {
            alarmManager.cancel(clockOperation)
            clockOperation.cancel()
            sync.updateSettings { initial.settings }
        }
    }
}
