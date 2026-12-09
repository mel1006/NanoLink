package com.example.nanolink.domain

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SunrisePlannerTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val settings = SyncSettings(enabled = true, revision = 7)

    @Test
    fun startsAt0630For0700Alarm() {
        val alarm = local("2026-12-09T07:00")
        val plan = plan(alarm, local("2026-12-09T06:00")).start!!
        assertEquals(local("2026-12-09T06:30"), plan.startAt)
        assertEquals(Duration.ofMinutes(30), plan.duration)
        assertEquals(Occurrence(alarm, 7), plan.occurrence)
    }

    @Test
    fun lateObservationShortensFadeToRemainingTime() {
        val alarm = local("2026-12-09T07:00")
        val now = local("2026-12-09T06:50")
        val plan = plan(alarm, now).start!!
        assertEquals(now, plan.startAt)
        assertEquals(Duration.ofMinutes(10), plan.duration)
    }

    @Test
    fun skipsAtAndAfterAlarmTime() {
        val alarm = local("2026-12-09T07:00")
        assertTrue(plan(alarm, alarm.minusMillis(1)).durationIsPositive())
        assertEquals(PlanStatus.EXPIRED, plan(alarm, alarm).status)
        assertNull(plan(alarm, alarm.plusSeconds(1)).start)
    }

    @Test
    fun morningWindowUsesLocalAlarmAndIncludesOnlyItsLowerBoundary() {
        val morning = settings.copy(morningOnly = true)
        val now = local("2026-12-09T02:00")
        assertEquals(PlanStatus.FILTERED, plan(local("2026-12-09T03:00"), now, morning).status)
        assertEquals(PlanStatus.FILTERED, plan(local("2026-12-09T03:59"), now, morning).status)
        assertEquals(PlanStatus.READY, plan(local("2026-12-09T04:00"), now, morning).status)
        assertEquals(
            local("2026-12-09T03:40"),
            plan(local("2026-12-09T04:10"), now, morning).start?.startAt,
        )
        assertEquals(PlanStatus.READY, plan(local("2026-12-09T10:59"), now, morning).status)
        assertEquals(PlanStatus.FILTERED, plan(local("2026-12-09T11:00"), now, morning).status)
        assertEquals(PlanStatus.READY, plan(local("2026-12-09T03:00"), now).status)
    }

    @Test
    fun repeatedLocalTimeUsesEachAlarmsActualInstant() {
        val repeatedTime = LocalDateTime.parse("2026-10-25T02:10").atZone(zone)
        val earlyAlarm = repeatedTime.withEarlierOffsetAtOverlap().toInstant()
        val lateAlarm = repeatedTime.withLaterOffsetAtOverlap().toInstant()
        val now = local("2026-10-25T01:00")
        val early = plan(earlyAlarm, now).start!!
        val late = plan(lateAlarm, now).start!!

        assertNotEquals(early.occurrence, late.occurrence)
        assertEquals(Duration.ofHours(1), Duration.between(early.startAt, late.startAt))
        assertEquals(Duration.ofMinutes(30), Duration.between(early.startAt, earlyAlarm))
        assertEquals(Duration.ofMinutes(30), Duration.between(late.startAt, lateAlarm))
        assertEquals(ZoneOffset.ofHours(2), late.startAt.atZone(zone).offset)
    }

    @Test
    fun disabledAndMissingAlarmDoNotProduceStarts() {
        val now = local("2026-12-09T06:00")
        assertEquals(PlanStatus.DISABLED, plan(now.plusSeconds(3600), now, SyncSettings()).status)
        assertEquals(PlanStatus.NO_ALARM, plan(null, now).status)
    }

    private fun local(value: String): Instant = LocalDateTime.parse(value).atZone(zone).toInstant()

    private fun plan(alarm: Instant?, now: Instant, settings: SyncSettings = this.settings): PlanResult =
        SunrisePlanner.plan(alarm, Clock.fixed(now, zone).instant(), zone, settings)

    private fun PlanResult.durationIsPositive(): Boolean = start?.duration?.isPositive == true
}
