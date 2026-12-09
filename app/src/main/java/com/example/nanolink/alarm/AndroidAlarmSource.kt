package com.example.nanolink.alarm

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.provider.Settings
import com.example.nanolink.domain.AlarmSource
import java.time.Instant

/** Snapshot of the next alarm Android advertises, regardless of which clock app owns it. */
class AndroidAlarmSource(context: Context) : AlarmSource {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    override fun nextAlarm(): Instant? =
        alarmManager.nextAlarmClock?.triggerTime?.let(Instant::ofEpochMilli)
}

internal class SystemAlarmSignals(context: Context) {
    private val context = context.applicationContext
    private val alarmManager = this.context.getSystemService(AlarmManager::class.java)

    fun canScheduleExactAlarms(): Boolean = alarmManager.canScheduleExactAlarms()

    fun exactAlarmAccessIntent(): Intent =
        Intent(
            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
            Uri.fromParts("package", context.packageName, null),
        )

    /** Register once in Application.onCreate so the listener survives Activity recreation. */
    fun registerProcessReceiver() {
        context.registerReceiver(
            AlarmChangeReceiver(),
            IntentFilter().apply {
                addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
                addAction(Intent.ACTION_USER_UNLOCKED)
            },
            Context.RECEIVER_NOT_EXPORTED,
        )
    }
}
