package dev.oneapp.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

/** The only place the app asks for the time. Tests move it by hand (TestClock). */
interface AppClock {
    fun now(): Long
    fun zone(): ZoneId
}

object SystemClock : AppClock {
    override fun now(): Long = System.currentTimeMillis()
    override fun zone(): ZoneId = ZoneId.systemDefault()
}

fun AppClock.today(): LocalDate = dayOf(now())
fun AppClock.dayOf(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(zone()).toLocalDate()
fun AppClock.at(day: LocalDate, time: LocalTime): Long = day.atTime(time).atZone(zone()).toInstant().toEpochMilli()

const val HOUR_MS = 3_600_000L
const val DAY_MS = 24 * HOUR_MS

object Ids {
    fun new(): String = UUID.randomUUID().toString()
    /** The same words always give the same id, so the same outside thing is never added twice. */
    fun from(key: String): String = UUID.nameUUIDFromBytes(key.toByteArray()).toString()
}
