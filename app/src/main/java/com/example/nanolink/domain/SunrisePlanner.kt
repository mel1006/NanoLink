package com.example.nanolink.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

object SunrisePlanner {
    private val morningStart = LocalTime.of(4, 0)
    private val morningEnd = LocalTime.of(11, 0)

    fun plan(alarm: Instant?, now: Instant, zone: ZoneId, settings: SyncSettings): PlanResult {
        if (!settings.enabled) return PlanResult(PlanStatus.DISABLED)
        if (alarm == null) return PlanResult(PlanStatus.NO_ALARM)
        if (now >= alarm) return PlanResult(PlanStatus.EXPIRED)

        val localAlarm = alarm.atZone(zone).toLocalTime()
        if (settings.morningOnly && (localAlarm < morningStart || localAlarm >= morningEnd)) {
            return PlanResult(PlanStatus.FILTERED)
        }

        val nominalStart = alarm.minus(Duration.ofMinutes(settings.leadMinutes.toLong()))
        val start = maxOf(nominalStart, now)
        return PlanResult(
            PlanStatus.READY,
            PlannedStart(
                Occurrence(alarm, settings.revision),
                start,
                Duration.between(start, alarm),
                settings.startBrightness,
                settings.targetBrightness,
            ),
        )
    }
}
