package uz.ekadr.employee.core.util

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * A point in time — the Swift `Date` of the iOS app. Serialized as ISO 8601 (`2026-12-16T07:00:00Z`);
 * `yyyy-MM-dd` and fractional seconds are accepted when decoding (`APIDate.parse`).
 */
typealias EKDate = @Serializable(with = InstantSerializer::class) Instant

object InstantSerializer : KSerializer<Instant> {
    override val descriptor = PrimitiveSerialDescriptor("EKDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: Instant) = encoder.encodeString(APIDate.format(value))
    override fun deserialize(decoder: Decoder): Instant {
        val s = decoder.decodeString()
        return APIDate.parse(s) ?: throw IllegalArgumentException("Unsupported date: $s")
    }
}

object APIDate {
    private val day = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    fun parse(s: String): Instant? =
        runCatching { OffsetDateTime.parse(s).toInstant() }.getOrNull()
            ?: runCatching { Instant.parse(s) }.getOrNull()
            ?: runCatching { LocalDate.parse(s, day).atStartOfDay(EKCalendar.zone).toInstant() }.getOrNull()

    /** ISO 8601 without fractional seconds (the iOS `.iso8601` encoder). */
    fun format(i: Instant): String = DateTimeFormatter.ISO_INSTANT.format(i.truncatedTo(ChronoUnit.SECONDS))

    /** `yyyy-MM-dd` in the device time zone (query parameters for date ranges). */
    fun dayString(date: Instant): String = day.format(date.atZone(EKCalendar.zone))
}

/** Gregorian calendar, week starting on Monday (Uzbekistan), current time zone. */
object EKCalendar {
    val zone: ZoneId get() = ZoneId.systemDefault()
    val firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY
}

fun now(): Instant = Instant.now()

val Instant.zoned: ZonedDateTime get() = atZone(EKCalendar.zone)
val Instant.localDate: LocalDate get() = zoned.toLocalDate()
val Instant.startOfDay: Instant get() = localDate.atStartOfDay(EKCalendar.zone).toInstant()
val Instant.isToday: Boolean get() = localDate == LocalDate.now(EKCalendar.zone)
val Instant.isYesterday: Boolean get() = localDate == LocalDate.now(EKCalendar.zone).minusDays(1)
val Instant.isWeekend: Boolean get() = zoned.dayOfWeek.let { it == DayOfWeek.SATURDAY || it == DayOfWeek.SUNDAY }
val Instant.startOfMonth: Instant get() = localDate.withDayOfMonth(1).atStartOfDay(EKCalendar.zone).toInstant()
val Instant.startOfWeek: Instant
    get() = localDate.with(TemporalAdjusters.previousOrSame(EKCalendar.firstDayOfWeek)).atStartOfDay(EKCalendar.zone).toInstant()

fun Instant.addingDays(days: Int): Instant = zoned.plusDays(days.toLong()).toInstant()
fun Instant.addingMonths(months: Int): Instant = zoned.plusMonths(months.toLong()).toInstant()
fun Instant.addingMinutes(minutes: Int): Instant = plusSeconds(minutes * 60L)
fun Instant.addingSeconds(seconds: Long): Instant = plusSeconds(seconds)

/** Same day at `minutes` after midnight. */
fun Instant.at(minutes: Int): Instant =
    localDate.atStartOfDay().plusMinutes(minutes.toLong()).atZone(EKCalendar.zone).toInstant()

/** Minutes since midnight. */
val Instant.minuteOfDay: Int get() = zoned.let { it.hour * 60 + it.minute }

/** Calendar weekday number like Foundation: 1 = Sunday … 7 = Saturday. */
val Instant.weekdayNumber: Int get() = zoned.dayOfWeek.value % 7 + 1

val Instant.year: Int get() = zoned.year
val Instant.month: Int get() = zoned.monthValue
val Instant.dayOfMonth: Int get() = zoned.dayOfMonth

fun Instant.isSameDay(other: Instant): Boolean = localDate == other.localDate
fun Instant.isSameMonth(other: Instant): Boolean =
    zoned.let { a -> other.zoned.let { b -> a.year == b.year && a.monthValue == b.monthValue } }

/** Seconds from `other` to this (Swift `timeIntervalSince`). */
fun Instant.secondsSince(other: Instant): Double = Duration.between(other, this).toMillis() / 1000.0
val Instant.secondsFromNow: Double get() = secondsSince(Instant.now())

fun dateOf(y: Int, m: Int, d: Int): Instant = LocalDate.of(y, m, d).atStartOfDay(EKCalendar.zone).toInstant()
fun LocalDateTime.toInstantLocal(): Instant = atZone(EKCalendar.zone).toInstant()
