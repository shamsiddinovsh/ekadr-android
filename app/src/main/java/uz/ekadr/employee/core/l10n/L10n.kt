package uz.ekadr.employee.core.l10n

import android.content.Context
import android.util.Log
import kotlinx.serialization.Serializable
import uz.ekadr.employee.BuildConfig
import java.util.Locale

/** Languages supported by the app. Uzbek (Latin) is the default. */
@Serializable
enum class AppLanguage {
    uz, ru, en;

    /** Name of the language written in that language (never translated). */
    val nativeName: String
        get() = when (this) {
            uz -> "O‘zbekcha"
            ru -> "Русский"
            en -> "English"
        }

    /** Short label for the language switcher, in the language's own script (never translated). */
    val shortCode: String
        get() = when (this) {
            uz -> "O‘z"
            ru -> "Ру"
            en -> "En"
        }

    val locale: Locale
        get() = when (this) {
            uz -> Locale.forLanguageTag("uz-Latn-UZ")
            ru -> Locale.forLanguageTag("ru-RU")
            en -> Locale.forLanguageTag("en-US")
        }
}

/**
 * Runtime localizer. Reads `assets/l10n/<lang>.strings` (the same files as the iOS
 * `<lang>.lproj/Localizable.strings`) for the language chosen inside the app — independent of the
 * device language — and falls back to Uzbek.
 */
object Localizer {
    var language: AppLanguage = AppLanguage.uz
        private set
    private val tables = mutableMapOf<AppLanguage, Map<String, String>>()
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun setLanguage(language: AppLanguage) {
        this.language = language
    }

    private fun table(lang: AppLanguage): Map<String, String> = tables.getOrPut(lang) {
        val ctx = appContext ?: return emptyMap()
        val base = runCatching { ctx.assets.open("l10n/${lang.name}.strings").bufferedReader().use { parse(it.readText()) } }
            .getOrDefault(emptyMap())
        // Android wording for platform-specific keys (biometric name, system Settings paths, FCM).
        val overrides = runCatching { ctx.assets.open("l10n/${lang.name}.android.strings").bufferedReader().use { parse(it.readText()) } }
            .getOrDefault(emptyMap())
        base + overrides
    }

    fun string(key: String): String {
        table(language)[key]?.let { return it }
        table(AppLanguage.uz)[key]?.let { return it }
        if (BuildConfig.DEBUG) Log.w("eKadr", "Missing localization key: $key")
        return key
    }

    fun has(key: String): Boolean = table(language).containsKey(key)

    /** `"key" = "value";` lines (Apple `.strings` format); `%@` becomes `%s`. */
    internal fun parse(text: String): Map<String, String> {
        val out = HashMap<String, String>(1024)
        var i = 0
        val n = text.length
        fun readQuoted(): String? {
            while (i < n && text[i] != '"') {
                if (text.startsWith("/*", i)) { val e = text.indexOf("*/", i + 2); i = if (e < 0) n else e + 2; continue }
                if (text.startsWith("//", i)) { val e = text.indexOf('\n', i); i = if (e < 0) n else e + 1; continue }
                i++
            }
            if (i >= n) return null
            i++
            val sb = StringBuilder()
            while (i < n && text[i] != '"') {
                val c = text[i]
                if (c == '\\' && i + 1 < n) {
                    when (val e = text[i + 1]) {
                        'n' -> sb.append('\n')
                        't' -> sb.append('\t')
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        else -> { sb.append('\\'); sb.append(e) }
                    }
                    i += 2
                } else { sb.append(c); i++ }
            }
            i++
            return sb.toString()
        }
        while (i < n) {
            val key = readQuoted() ?: break
            val eq = text.indexOf('=', i)
            if (eq < 0) break
            i = eq + 1
            val value = readQuoted() ?: break
            out[key] = value.replace("%@", "%s")
            val semi = text.indexOf(';', i)
            i = if (semi < 0) n else semi + 1
        }
        return out
    }
}

/** Localized string for `key`. */
fun L(key: String): String = Localizer.string(key)

/** Localized format string for `key`, filled with `args`. */
fun L(key: String, vararg args: Any?): String =
    runCatching { String.format(Localizer.language.locale, Localizer.string(key), *args) }.getOrElse { Localizer.string(key) }

/**
 * Pluralized count, e.g. `LPlural("unit.day", 5)` → "5 kun" / "5 дней" / "5 days".
 * Keys: `<base>.one`, `<base>.few`, `<base>.many` (only `.many` is required).
 */
fun LPlural(base: String, count: Int): String {
    val form = when (Localizer.language) {
        AppLanguage.ru -> {
            val n10 = count % 10
            val n100 = count % 100
            when {
                n10 == 1 && n100 != 11 -> "one"
                n10 in 2..4 && n100 !in 12..14 -> "few"
                else -> "many"
            }
        }
        AppLanguage.en -> if (count == 1) "one" else "many"
        AppLanguage.uz -> "many"
    }
    val key = "$base.$form"
    val format = if (Localizer.has(key)) Localizer.string(key) else Localizer.string("$base.many")
    return runCatching { String.format(Localizer.language.locale, format, count) }.getOrElse { format }
}
