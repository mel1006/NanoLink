package com.example.nanolink.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import com.example.nanolink.NanoLinkApplication
import com.example.nanolink.sync.AndroidAlarmSync
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class SunriseStartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val occurrence = AndroidStartScheduler.occurrence(intent) ?: return
        runAlarmReceiver(context) { deliver(occurrence) }
    }
}

internal fun BroadcastReceiver.runAlarmReceiver(
    context: Context,
    action: suspend AndroidAlarmSync.() -> Unit,
) {
    val sync = (context.applicationContext as NanoLinkApplication).alarmSync
    val wakeLock = context.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NanoLink:AlarmReceiver")
        .apply {
            setReferenceCounted(false)
            acquire(9_000)
        }
    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try {
            val finished = withTimeoutOrNull(8_000) {
                sync.action()
                true
            }
            if (finished == null) Log.w("NanoLinkAlarm", "Alarm receiver timed out")
        } catch (_: IOException) {
            Log.w("NanoLinkAlarm", "Alarm state unavailable")
        } finally {
            pendingResult.finish()
            wakeLock.release()
        }
    }
}
