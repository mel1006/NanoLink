package com.example.nanolink.sync

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.await
import com.example.nanolink.alarm.AndroidStartScheduler
import com.example.nanolink.alarm.SystemAlarmSignals
import com.example.nanolink.domain.AlarmSource
import com.example.nanolink.domain.AppStore
import com.example.nanolink.domain.CanvasController
import com.example.nanolink.domain.Occurrence
import com.example.nanolink.domain.SyncSettings
import java.io.IOException
import java.time.Clock
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AndroidAlarmSync(
    context: Context,
    store: AppStore,
    alarmSource: AlarmSource,
    canvas: CanvasController,
) {
    private val context = context.applicationContext
    private val signals = SystemAlarmSignals(this.context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sync = AlarmSync(
        store, alarmSource, canvas, AndroidStartScheduler(this.context),
        ::updatePeriodicWork, Clock.systemUTC(), ZoneId::systemDefault,
    )

    fun start() {
        signals.registerProcessReceiver()
        requestReconcile()
    }

    fun requestReconcile() {
        scope.launch {
            try {
                reconcile()
            } catch (_: IOException) {
                Log.w("NanoLinkAlarm", "Alarm state unavailable")
            }
        }
    }

    /** Keeps user changes and automatic light commands in the same process-wide sequence. */
    suspend fun updateSettings(update: (SyncSettings) -> SyncSettings) = sync.updateSettings(update)

    fun hasExactAlarmAccess(): Boolean = signals.canScheduleExactAlarms()

    fun exactAlarmAccessIntent(): Intent = signals.exactAlarmAccessIntent()

    internal suspend fun reconcile() = sync.reconcile()

    internal suspend fun deliver(occurrence: Occurrence) = sync.deliver(occurrence)

    private suspend fun updatePeriodicWork(enabled: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (enabled) {
            val work = PeriodicWorkRequestBuilder<AlarmReconcileWorker>(15, TimeUnit.MINUTES)
                .setInitialDelay(15, TimeUnit.MINUTES)
                .build()
            workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, work).await()
        } else {
            workManager.cancelUniqueWork(WORK_NAME).await()
        }
    }

    private companion object {
        const val WORK_NAME = "nanolink-alarm-reconcile"
    }
}
