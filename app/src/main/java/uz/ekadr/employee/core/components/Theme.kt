package uz.ekadr.employee.core.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Current appearance, set by the root view from the theme preference and the system setting. */
object EKAppearance {
    var isDark by mutableStateOf(false)
}

fun hex(v: Long, alpha: Float = 1f): Color = Color(
    red = ((v shr 16) and 0xFF) / 255f,
    green = ((v shr 8) and 0xFF) / 255f,
    blue = (v and 0xFF) / 255f,
    alpha = alpha,
)

/** Centralized eKadr color tokens. Every token is dynamic (light / dark) — same values as iOS. */
object EKColor {
    fun dynamic(light: Long, dark: Long): Color = if (EKAppearance.isDark) hex(dark) else hex(light)

    val navy get() = dynamic(0x0B2033, 0x0F2638)
    val navyDeep get() = dynamic(0x071521, 0x0A1A28)
    val brandBlue get() = dynamic(0x2457E6, 0x6F8DFF)
    /** Fill for primary buttons: keeps white labels ≥ 4.5:1 in both appearances. */
    val actionBlue get() = dynamic(0x2457E6, 0x3A5BE8)
    val actionTeal get() = dynamic(0x0CA8A4, 0x0E8E8B)
    val teal get() = dynamic(0x08A6A6, 0x2CC4C0)
    val lightTeal get() = dynamic(0xE8F7F6, 0x0F2E31)
    val blueSoft get() = dynamic(0xEAF0FE, 0x17264A)
    /** Tinted panel fill (home metrics, quick actions, task list): clearly separated from `background`. */
    val panelTint get() = dynamic(0xEDF2FE, 0x16233F)
    /** Hairline border for `panelTint` panels. */
    val panelBorder get() = dynamic(0xDCE5FB, 0x26365C)

    val background get() = dynamic(0xF6F9FA, 0x0A1118)
    val surface get() = dynamic(0xFFFFFF, 0x121C25)
    val surfaceMuted get() = dynamic(0xF1F5F7, 0x18242F)
    val border get() = dynamic(0xE5ECEF, 0x22313D)

    val textPrimary get() = dynamic(0x102A43, 0xE8EEF4)
    val textSecondary get() = dynamic(0x5E6E82, 0x9AABBD)
    val textTertiary get() = dynamic(0x8A99AA, 0x6E8095)
    val onPrimary = Color.White

    val success get() = dynamic(0x16A477, 0x2FC48F)
    val successSoft get() = dynamic(0xE4F6EF, 0x10302A)
    val warning get() = dynamic(0xF2A93B, 0xF5B85A)
    val warningText get() = dynamic(0xA86A0C, 0xF5B85A)
    val warningSoft get() = dynamic(0xFDF3E2, 0x33270F)
    val error get() = dynamic(0xE45D65, 0xF07A81)
    val errorSoft get() = dynamic(0xFCEBEC, 0x3A1C20)

    /** Hero cards (attendance, payroll): the logo's blue gradient. */
    val heroGradientColors get() = listOf(dynamic(0x4262F5, 0x3A52E0), dynamic(0x3248E6, 0x2A36B8), dynamic(0x1E2296, 0x181C78))
    val heroGradient: Brush get() = Brush.linearGradient(heroGradientColors, start = Offset.Zero, end = Offset.Infinite)

    /** Logo blues (AnimatedBrandMark gradient), light → deep. */
    val logoBlueLight get() = dynamic(0x4A6CFF, 0x6F8DFF)
    val logoBlue get() = dynamic(0x3248E6, 0x4A63F5)
    val logoBlueDeep get() = dynamic(0x1E2296, 0x3A3FD6)
    val logoColors get() = listOf(logoBlueLight, logoBlue, logoBlueDeep)

    val brandGradient: Brush
        get() = Brush.linearGradient(listOf(hex(0x4A6CFF), hex(0x3248E6), hex(0x1E2296)), start = Offset.Zero, end = Offset.Infinite)
}

// MARK: - Spacing, radius, icons

object EKSpacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 24.dp
    val xxl = 32.dp
    /** Horizontal page margin. */
    val page = 20.dp
}

object EKRadius {
    val xs = 10.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 24.dp
}

object EKIconSize {
    val sm = 16.dp
    val md = 20.dp
    val lg = 24.dp
    val xl = 28.dp
    /** Minimum comfortable touch target. */
    val touch = 44.dp
}

// MARK: - Typography (iOS text-style sizes at the default content size)

object EKFont {
    private fun s(size: Int, weight: FontWeight = FontWeight.Normal, lh: Int? = null) =
        TextStyle(fontSize = size.sp, fontWeight = weight, lineHeight = (lh ?: (size * 1.25).toInt()).sp, fontFamily = FontFamily.Default)

    val display = s(34, FontWeight.Bold, 41)
    val title = s(22, FontWeight.Bold, 28)
    val title3 = s(20, FontWeight.SemiBold, 25)
    val headline = s(17, FontWeight.SemiBold, 22)
    val body = s(17, lh = 22)
    val bodyMedium = s(17, FontWeight.Medium, 22)
    val callout = s(16, lh = 21)
    val subheadline = s(15, lh = 20)
    val subheadlineMedium = s(15, FontWeight.Medium, 20)
    val footnote = s(13, lh = 18)
    val caption = s(12, lh = 16)
    val captionMedium = s(12, FontWeight.Medium, 16)
    /** Large numeric figures (clock, balances). */
    val metric = s(34, FontWeight.Bold, 41).copy(fontFeatureSettings = "tnum")
    val metricSmall = s(22, FontWeight.Bold, 28).copy(fontFeatureSettings = "tnum")

    fun system(size: Int, weight: FontWeight = FontWeight.Normal) = s(size, weight)
}

val OneLine = TextOverflow.Ellipsis

// MARK: - Surfaces

/**
 * Standard eKadr card surface. `background == null` = the standard tinted panel (`panelTint` + `panelBorder`);
 * a colour = a semantic card (warning, teal…).
 */
fun Modifier.ekCard(padding: Dp = EKSpacing.md, radius: Dp = EKRadius.lg, background: Color? = null): Modifier {
    val shape = RoundedCornerShape(radius)
    val borderColor = if (background == null) EKColor.panelBorder else EKColor.border.copy(alpha = if (EKAppearance.isDark) 1f else 0.7f)
    return this
        .shadow(if (EKAppearance.isDark) 0.dp else 3.dp, shape, ambientColor = Color.Black.copy(alpha = 0.04f), spotColor = Color.Black.copy(alpha = 0.06f))
        .background(background ?: EKColor.panelTint, shape)
        .border(1.dp, borderColor, shape)
        .padding(padding)
}

fun Modifier.ekShadow(radius: Dp = 16.dp, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(EKRadius.md)): Modifier =
    shadow(if (EKAppearance.isDark) 8.dp else 6.dp, shape, ambientColor = Color.Black.copy(alpha = if (EKAppearance.isDark) 0.35f else 0.08f),
        spotColor = Color.Black.copy(alpha = if (EKAppearance.isDark) 0.35f else 0.1f))
