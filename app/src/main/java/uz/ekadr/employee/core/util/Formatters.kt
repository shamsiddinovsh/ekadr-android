package uz.ekadr.employee.core.util

import android.text.format.DateFormat
import uz.ekadr.employee.core.l10n.AppLanguage
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.l10n.LPlural
import uz.ekadr.employee.core.l10n.Localizer
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Locale-aware formatting helpers. Formatters are rebuilt when the language changes. */
object EKFormat {
    private val cache = HashMap<String, DateTimeFormatter>()
    private var cacheLanguage: AppLanguage? = null

    private fun formatter(template: String, fixed: Boolean = false): DateTimeFormatter {
        if (cacheLanguage != Localizer.language) {
            cache.clear()
            cacheLanguage = Localizer.language
        }
        val key = (if (fixed) "F:" else "T:") + template
        return cache.getOrPut(key) {
            val locale = Localizer.language.locale
            val pattern = if (fixed) template else DateFormat.getBestDateTimePattern(locale, template)
            DateTimeFormatter.ofPattern(pattern, locale).withZone(EKCalendar.zone)
        }
    }

    private fun String.capitalizedLocale(): String =
        split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(Localizer.language.locale) } }

    /** 09:05 */
    fun time(date: Instant): String = formatter("HH:mm", true).format(date)
    /** 25.04.2025 */
    fun shortDate(date: Instant): String = formatter("dd.MM.yyyy", true).format(date)

    /** 25-aprel 2025 / 25 апреля 2025 / April 25, 2025 */
    fun longDate(date: Instant): String = when (Localizer.language) {
        AppLanguage.uz -> "${formatter("d", true).format(date)}-${monthName(date).lowercase(Localizer.language.locale)} ${formatter("yyyy", true).format(date)}"
        else -> formatter("d MMMM yyyy").format(date)
    }

    /** 25-aprel / 25 апреля / April 25 */
    fun dayMonth(date: Instant): String = when (Localizer.language) {
        AppLanguage.uz -> "${formatter("d", true).format(date)}-${monthName(date).lowercase(Localizer.language.locale)}"
        else -> formatter("d MMMM").format(date)
    }

    /** 25 Apr */
    fun dayMonthShort(date: Instant): String = formatter("d MMM").format(date)

    /** Dekabr 2026 */
    fun monthYear(date: Instant): String = formatter("LLLL yyyy", true).format(date).capitalizedLocale()

    fun monthName(date: Instant, genitive: Boolean = false): String =
        formatter(if (genitive) "MMMM" else "LLLL", true).format(date)

    /** Dushanba */
    fun weekday(date: Instant): String = formatter("EEEE", true).format(date).capitalizedLocale()

    /** Du */
    fun weekdayShort(date: Instant): String {
        val full = formatter("EEEE", true).format(date)
        return full.take(2).capitalizedLocale()
    }

    /** "Dek", "Apr" … (3-letter month for date tiles). */
    fun monthAbbrev(date: Instant): String = monthName(date).take(3).capitalizedLocale()

    /** "Dush", "Sesh" … (3-letter weekday). */
    fun weekdayAbbrev(date: Instant): String =
        formatter("EEE", true).format(date).capitalizedLocale().replace(".", "")

    fun dayNumber(date: Instant): String = formatter("d", true).format(date)

    /** 25.04.2025, 14:00 */
    fun dateTime(date: Instant): String = "${shortDate(date)}, ${time(date)}"

    /** "Bugun, 14:00", "Kecha, 09:12" or "25.04.2025, 14:00". */
    fun relative(date: Instant): String = when {
        date.isToday -> "${L("common.today")}, ${time(date)}"
        date.isYesterday -> "${L("common.yesterday")}, ${time(date)}"
        else -> dateTime(date)
    }

    /** 7 soat 30 daqiqa → "7 s 30 daq" compact form. */
    fun duration(minutes: Int, compact: Boolean = true): String {
        val m = maxOf(0, minutes)
        val h = m / 60
        val r = m % 60
        if (compact) {
            if (h == 0) return L("duration.m", r)
            if (r == 0) return L("duration.h", h)
            return L("duration.hm", h, r)
        }
        if (h == 0) return LPlural("unit.minute", r)
        if (r == 0) return LPlural("unit.hour", h)
        return "${LPlural("unit.hour", h)} ${LPlural("unit.minute", r)}"
    }

    /** "09:00" from minutes after midnight. */
    fun clock(minutes: Int): String = String.format(java.util.Locale.US, "%02d:%02d", minutes / 60, minutes % 60)

    /** 12 500 000 so‘m */
    fun money(amount: Double, currency: Boolean = true): String {
        val symbols = DecimalFormatSymbols(Localizer.language.locale).apply { groupingSeparator = ' ' }
        val f = DecimalFormat("#,##0", symbols)
        val s = f.format(amount.roundToLong())
        return if (currency) "$s ${L("currency.uzs")}" else s
    }

    fun fileSize(bytes: Long): String {
        val locale = Localizer.language.locale
        return when {
            bytes < 1_000 -> "$bytes B"
            bytes < 1_000_000 -> "${(bytes / 1_000.0).roundToInt()} KB"
            else -> String.format(locale, "%.1f MB", bytes / 1_000_000.0)
        }
    }

    fun percent(value: Double): String = "${(value * 100).roundToInt()}%"
}

/** Simple deterministic pseudo-random generator so mock data is stable between launches (same as iOS). */
class SeededRandom(seed: Long) {
    private var state: Long = seed + -0x61c8864680b583ebL

    fun next(): ULong {
        state = state * 6364136223846793005L + 1442695040888963407L
        var z = state.toULong()
        z = (z xor (z shr 30)) * 0xBF58476D1CE4E5B9uL
        z = (z xor (z shr 27)) * 0x94D049BB133111EBuL
        return z xor (z shr 31)
    }

    fun int(range: IntRange): Int =
        range.first + (next() % (range.last - range.first + 1).toULong()).toInt()

    fun chance(p: Double): Boolean = (next() % 10_000uL).toDouble() / 10_000 < p
}

val String.trimmed: String get() = trim()

/** Digits only — used to compare phone numbers. */
val String.digits: String get() = filter { it.isDigit() }

val String.isValidEmail: Boolean
    get() = Regex("^[A-Z0-9a-z._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$").matches(this)

/** Uzbekistan mobile number: +998 XX XXX XX XX (12 digits incl. country code) or 9 local digits. */
val String.isValidUzPhone: Boolean
    get() {
        val d = digits
        return (d.length == 12 && d.startsWith("998")) || d.length == 9
    }

/** "AB 1234567" → "AB •••• 567" */
fun String.masked(keepLast: Int = 3, keepFirst: Int = 0): String {
    if (length <= keepLast + keepFirst) return this
    return "${take(keepFirst)}•••• ${takeLast(keepLast)}".trim()
}
