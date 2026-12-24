package dev.oneapp.core

import java.time.LocalDateTime
import java.time.ZoneId

/** A clock that stands still until it is moved. Used by every test, and by the "pretend months" checks. */
class TestClock(start: String = "2027-01-04T07:30", private val zone: ZoneId = ZoneId.of("Asia/Kolkata")) : AppClock {
    private var at = LocalDateTime.parse(start).atZone(zone).toInstant().toEpochMilli()
    override fun now(): Long = at
    override fun zone(): ZoneId = zone
    fun forward(days: Long = 0, hours: Long = 0, minutes: Long = 0) { at += days * DAY_MS + hours * HOUR_MS + minutes * 60_000 }
    fun set(local: String) { at = LocalDateTime.parse(local).atZone(zone).toInstant().toEpochMilli() }
}
