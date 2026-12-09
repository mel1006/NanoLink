package com.example.nanolink.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.nanolink.domain.Occurrence
import com.example.nanolink.domain.PlannedStart
import com.example.nanolink.sync.StartScheduler
import java.time.Instant

internal class AndroidStartScheduler(context: Context) : StartScheduler {
    private val context = context.applicationContext
    private val alarmManager = this.context.getSystemService(AlarmManager::class.java)
    private var scheduled: PlannedStart? = null

    override fun hasAccess(): Boolean = alarmManager.canScheduleExactAlarms()

    override fun schedule(start: PlannedStart, now: Instant) {
        if (!hasAccess()) {
            cancel()
            return
        }

        val previous = scheduled
        val pending = findPendingIntent()
        if (
            previous?.occurrence == start.occurrence && pending != null &&
            (previous.startAt == start.startAt || previous.startAt <= now && start.startAt == now)
        ) {
            return
        }

        val operation = PendingIntent.getBroadcast(
            context,
            START_REQUEST,
            startIntent().apply {
                putExtra(EXTRA_ALARM_AT, start.occurrence.alarmAt.toEpochMilli())
                putExtra(EXTRA_REVISION, start.occurrence.revision)
            },
            INTENT_FLAGS or PendingIntent.FLAG_CANCEL_CURRENT,
        )

        try {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                start.startAt.toEpochMilli(),
                operation,
            )
            scheduled = start
        } catch (_: SecurityException) {
            // Exact alarm access can be revoked between the permission check and scheduling.
            alarmManager.cancel(operation)
            operation.cancel()
            scheduled = null
        }
    }

    override fun cancel() {
        scheduled = null
        findPendingIntent()?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
    }

    private fun findPendingIntent(): PendingIntent? = PendingIntent.getBroadcast(
        context, START_REQUEST, startIntent(), INTENT_FLAGS or PendingIntent.FLAG_NO_CREATE,
    )

    private fun startIntent() = Intent(context, SunriseStartReceiver::class.java).setAction(ACTION_START)

    companion object {
        private const val START_REQUEST = 1
        private const val INTENT_FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT
        private const val ACTION_START = "com.example.nanolink.action.START_SUNRISE"
        private const val EXTRA_ALARM_AT = "alarmAt"
        private const val EXTRA_REVISION = "revision"

        fun occurrence(intent: Intent): Occurrence? {
            if (intent.action != ACTION_START ||
                !intent.hasExtra(EXTRA_ALARM_AT) || !intent.hasExtra(EXTRA_REVISION)
            ) {
                return null
            }
            return Occurrence(
                Instant.ofEpochMilli(intent.getLongExtra(EXTRA_ALARM_AT, 0)),
                intent.getLongExtra(EXTRA_REVISION, 0),
            )
        }
    }
}
