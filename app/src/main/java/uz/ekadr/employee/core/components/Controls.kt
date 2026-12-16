package uz.ekadr.employee.core.components

import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.ekadr.employee.R
import uz.ekadr.employee.core.config.AppConfig
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.util.Haptics
import uz.ekadr.employee.data.model.BadgeTone

// MARK: - Press feedback

/** Pressed-state feedback shared by eKadr buttons (iOS `EKPressStyle`): scale + fade, no ripple. */
@Composable
fun Modifier.ekPressable(
    enabled: Boolean = true,
    scale: Float = 0.97f,
    role: Role = Role.Button,
    onClick: () -> Unit,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) scale else 1f, tween(150), label = "press")
    val a by animateFloatAsState(if (pressed) 0.88f else 1f, tween(150), label = "pressAlpha")
    return this
        .graphicsLayer { scaleX = s; scaleY = s; alpha = a }
        .clickable(interactionSource = source, indication = null, enabled = enabled, role = role, onClick = onClick)
}

// MARK: - Buttons

enum class PrimaryKind { brand, teal, destructive, light }

@Composable
fun PrimaryButton(
    title: String,
    modifier: Modifier = Modifier,
    icon: String? = null,
    kind: PrimaryKind = PrimaryKind.brand,
    isLoading: Boolean = false,
    isEnabled: Boolean = true,
    action: () -> Unit,
) {
    val bg = when (kind) {
        PrimaryKind.brand -> EKColor.actionBlue
        PrimaryKind.teal -> EKColor.actionTeal
        PrimaryKind.destructive -> EKColor.error
        PrimaryKind.light -> Color.White
    }
    val fg = if (kind == PrimaryKind.light) EKColor.navy else Color.White
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .ekPressable(enabled = isEnabled && !isLoading) { Haptics.tap(); action() }
            .background(bg.copy(alpha = if (isEnabled) 1f else 0.45f), RoundedCornerShape(14.dp))
            .padding(horizontal = EKSpacing.md)
            .semantics { contentDescription = title },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isLoading) {
            CircularProgressIndicator(color = fg, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(EKSpacing.xs))
        } else if (icon != null) {
            SFIcon(icon, 18.dp, fg)
            Spacer(Modifier.width(EKSpacing.xs))
        }
        Text(title, color = fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

enum class SecondaryKind { outline, tonal, plain }

@Composable
fun SecondaryButton(
    title: String,
    modifier: Modifier = Modifier,
    icon: String? = null,
    kind: SecondaryKind = SecondaryKind.tonal,
    tint: Color = EKColor.brandBlue,
    isLoading: Boolean = false,
    action: () -> Unit,
) {
    val shape = RoundedCornerShape(EKRadius.md)
    val bgMod = when (kind) {
        SecondaryKind.outline -> Modifier.border(1.2.dp, tint.copy(alpha = 0.4f), shape)
        SecondaryKind.tonal -> Modifier.background(tint.copy(alpha = 0.1f), shape)
        SecondaryKind.plain -> Modifier
    }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .ekPressable(enabled = !isLoading) { Haptics.tap(); action() }
            .then(bgMod)
            .padding(horizontal = EKSpacing.md),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isLoading) {
            CircularProgressIndicator(color = tint, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(EKSpacing.xs))
        } else if (icon != null) {
            SFIcon(icon, 17.dp, tint)
            Spacer(Modifier.width(EKSpacing.xs))
        }
        Text(title, style = EKFont.headline, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Round icon button with optional unread badge. Always ≥ 44 dp. */
@Composable
fun IconButton(
    systemName: String,
    accessibilityLabel: String,
    modifier: Modifier = Modifier,
    badge: Int = 0,
    tint: Color = EKColor.textPrimary,
    background: Color = EKColor.surface,
    iconSize: Dp = 18.dp,
    icon3D: EK3DKind? = null,
    action: () -> Unit,
) {
    val clear = background == Color.Transparent
    val label = if (badge > 0) "$accessibilityLabel, ${L("a11y.unread", badge)}" else accessibilityLabel
    Box(modifier.size(EKIconSize.touch).ekPressable(scale = 0.92f) { Haptics.tap(); action() }.semantics { contentDescription = label }) {
        Box(
            Modifier
                .fillMaxSize()
                .background(background, CircleShape)
                .then(if (clear) Modifier else Modifier.border(1.dp, EKColor.border, CircleShape)),
            contentAlignment = Alignment.Center,
        ) {
            if (icon3D != null) EK3DIcon(icon3D, iconSize * 1.55f) else SFIcon(systemName, iconSize + 2.dp, tint)
        }
        if (badge > 0) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = if (clear) (-2).dp else 4.dp, y = if (clear) 4.dp else (-2).dp)
                    .border(2.dp, EKColor.background, CircleShape)
                    .padding(2.dp)
                    .background(EKColor.error, CircleShape)
                    .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                    .padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (badge > 9) "9+" else "$badge", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, lineHeight = 13.sp)
            }
        }
    }
}

/** Small text link button ("Barchasi →"). */
@Composable
fun LinkButton(title: String, modifier: Modifier = Modifier, icon: String? = "arrow.right", action: () -> Unit) {
    Row(
        modifier.heightIn(min = EKIconSize.touch).clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = action),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = EKColor.brandBlue)
        if (icon != null) SFIcon(icon, 13.dp, EKColor.brandBlue)
    }
}

// MARK: - Badges

val BadgeTone.foreground: Color
    get() = when (this) {
        BadgeTone.success -> EKColor.success
        BadgeTone.warning -> EKColor.warningText
        BadgeTone.error -> EKColor.error
        BadgeTone.info -> EKColor.brandBlue
        BadgeTone.teal -> EKColor.teal
        BadgeTone.neutral -> EKColor.textSecondary
    }

val BadgeTone.background: Color
    get() = when (this) {
        BadgeTone.success -> EKColor.successSoft
        BadgeTone.warning -> EKColor.warningSoft
        BadgeTone.error -> EKColor.errorSoft
        BadgeTone.info -> EKColor.blueSoft
        BadgeTone.teal -> EKColor.lightTeal
        BadgeTone.neutral -> EKColor.surfaceMuted
    }

/** Solid accent for icons / dots. */
val BadgeTone.accent: Color get() = if (this == BadgeTone.warning) EKColor.warning else foreground

@Composable
fun StatusBadge(text: String, modifier: Modifier = Modifier, tone: BadgeTone = BadgeTone.neutral, icon: String? = null) {
    Row(
        modifier.background(tone.background, CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) SFIcon(icon, 11.dp, tone.foreground)
        Text(text, style = EKFont.captionMedium, color = tone.foreground, maxLines = 1)
    }
}

/** One calm style app-wide: a bare logo-blue linear icon sitting directly on its panel; only `.error` stays red. */
@Composable
fun IconTile(systemName: String, modifier: Modifier = Modifier, tone: BadgeTone = BadgeTone.info, size: Dp = 40.dp) {
    val tint = if (tone == BadgeTone.error) EKColor.error else EKColor.logoBlue
    Box(modifier.size(size), contentAlignment = Alignment.Center) { EKSymbol(systemName, size * 0.7f, tint) }
}

/** Soft square tile with a logo-blue icon — the leading mark of [IconHeader] and detail headers. */
@Composable
fun IconHeaderTile(systemName: String, modifier: Modifier = Modifier, size: Dp = 52.dp) {
    Box(modifier.size(size).background(EKColor.blueSoft, RoundedCornerShape(size * 0.28f)), contentAlignment = Alignment.Center) {
        EKSymbol(systemName, size * 0.5f, EKColor.logoBlue)
    }
}

/** Screen header: the icon tile on the left, the title and its explanation beside it (not stacked under the icon). */
@Composable
fun IconHeader(icon: String, title: String, subtitle: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(EKSpacing.md), verticalAlignment = Alignment.Top) {
        IconHeaderTile(icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = EKFont.title3, color = EKColor.textPrimary)
            Text(subtitle, style = EKFont.subheadline, color = EKColor.textSecondary)
        }
    }
}

@Composable
fun EmployeeAvatar(
    initials: String,
    modifier: Modifier = Modifier,
    imageData: ByteArray? = null,
    size: Dp = 56.dp,
    showsStatus: Boolean = false,
    statusColor: Color = EKColor.success,
) {
    val bitmap: ImageBitmap? = remember(imageData) {
        imageData?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull() }
    }
    Box(modifier.size(size)) {
        Box(
            Modifier.fillMaxSize().clip(CircleShape).border(if (size > 70.dp) 4.dp else 2.dp, EKColor.surface, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(bitmap, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(CircleShape))
                Box(Modifier.fillMaxSize().border(if (size > 70.dp) 4.dp else 2.dp, EKColor.surface, CircleShape))
            } else {
                Box(Modifier.fillMaxSize().background(EKColor.brandGradient))
                val fs = with(LocalDensity.current) { (size * 0.36f).toSp() }
                Text(initials, color = Color.White, fontSize = fs, fontWeight = FontWeight.Bold)
            }
        }
        if (showsStatus) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(size * 0.24f).background(statusColor, CircleShape).border(2.dp, EKColor.surface, CircleShape)
            )
        }
    }
}

/** The official eKadr mark with the "eKadr" wordmark set as text, mirroring the web BrandLogo component. */
@Composable
fun BrandLogo(modifier: Modifier = Modifier, height: Dp = 28.dp, showsWordmark: Boolean = true, showsTagline: Boolean = false, onDark: Boolean = false) {
    val density = LocalDensity.current
    Row(modifier.semantics { contentDescription = "eKadr" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(height * 0.22f)) {
        Image(
            painterResource(if (onDark) R.drawable.brand_mark_white else R.drawable.brand_mark), null,
            modifier = Modifier.height(height), contentScale = ContentScale.FillHeight,
        )
        if (showsWordmark) {
            if (showsTagline) {
                Box(Modifier.width(1.dp).height(height * 0.95f).background(if (onDark) Color.White.copy(alpha = 0.4f) else EKColor.border))
            }
            Column {
                Text(
                    "eKadr",
                    fontSize = with(density) { (height * 0.74f).toSp() }, fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp,
                    color = if (onDark) Color.White else EKColor.dynamic(0x171367, 0xFFFFFF),
                    lineHeight = with(density) { (height * 0.9f).toSp() },
                )
                if (showsTagline) {
                    Text(
                        L("brand.tagline"),
                        fontSize = with(density) { maxOf(8.dp, height * 0.26f).toSp() }, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp,
                        color = if (onDark) Color.White.copy(alpha = 0.75f) else EKColor.textSecondary,
                    )
                }
            }
        }
    }
}

/** Informational banner marking demo-only behaviour. Demo-only notices disappear in `api` mode. */
@Composable
fun DemoNotice(text: String, modifier: Modifier = Modifier, icon: String = "info.circle.fill", demoOnly: Boolean = true) {
    if (demoOnly && !AppConfig.shared.isDemo) return
    Row(
        modifier.fillMaxWidth().background(EKColor.blueSoft.copy(alpha = 0.7f), RoundedCornerShape(EKRadius.sm)).padding(EKSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs),
    ) {
        SFIcon(icon, 16.dp, EKColor.brandBlue)
        Text(text, style = EKFont.footnote, color = EKColor.textSecondary, modifier = Modifier.weight(1f))
    }
}

/** Circular progress indicator. */
@Composable
fun ProgressRing(
    progress: Double,
    modifier: Modifier = Modifier,
    lineWidth: Dp = 10.dp,
    track: Color = EKColor.border,
    tint: Color = EKColor.teal,
    gradient: List<Color>? = null,
) {
    val p by animateFloatAsState(progress.coerceIn(0.001, 1.0).toFloat(), tween(600), label = "ring")
    Canvas(modifier) {
        val lw = lineWidth.toPx()
        val d = size.minDimension - lw
        val tl = Offset((size.width - d) / 2, (size.height - d) / 2)
        drawArc(track, 0f, 360f, false, tl, Size(d, d), style = Stroke(lw))
        val brush = gradient?.let { Brush.linearGradient(it, start = Offset(0f, 0f), end = Offset(size.width, size.height)) }
        if (brush != null) drawArc(brush, -90f, 360f * p, false, tl, Size(d, d), style = Stroke(lw, cap = StrokeCap.Round))
        else drawArc(tint, -90f, 360f * p, false, tl, Size(d, d), style = Stroke(lw, cap = StrokeCap.Round))
    }
}

/** Soft linear calendar (thin rounded outline, binder rings, header line, date dots and a blue "today" mark). */
@Composable
fun EKCalendarIcon(modifier: Modifier = Modifier, size: Dp = 23.dp, color: Color = EKColor.textPrimary, accent: Color = EKColor.logoBlue) {
    Canvas(modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val lw = maxOf(1.3.dp.toPx(), w * 0.062f)
        val stroke = Stroke(lw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val bodyTL = Offset(w * 0.1f, h * 0.17f)
        drawRoundRect(color, bodyTL, Size(w * 0.8f, h * 0.76f), CornerRadius(w * 0.2f), style = stroke)
        val p = Path().apply {
            moveTo(w * 0.1f, h * 0.41f); lineTo(w * 0.9f, h * 0.41f)
            for (fx in listOf(0.34f, 0.66f)) { moveTo(w * fx, h * 0.07f); lineTo(w * fx, h * 0.26f) }
        }
        drawPath(p, color, style = stroke)
        val r = w * 0.052f
        val xs = listOf(0.33f, 0.5f, 0.67f).map { it * w }
        val ys = listOf(0.585f, 0.76f).map { it * h }
        ys.forEachIndexed { row, y ->
            xs.forEachIndexed { col, x ->
                val today = row == 1 && col == 1
                val rr = if (today) r * 1.5f else r
                drawRoundRect(
                    if (today) accent else color.copy(alpha = color.alpha * 0.55f),
                    Offset(x - rr, y - rr), Size(rr * 2, rr * 2), CornerRadius(rr * (if (today) 0.55f else 1f)),
                )
            }
        }
    }
}

// MARK: - 3D icons

/** Glossy 3D icons in the logo blues (same renders as iOS `Icon3D-*`). */
enum class EK3DKind(val res: Int) {
    clock(R.drawable.icon3d_clock), calendar(R.drawable.icon3d_calendar), umbrella(R.drawable.icon3d_umbrella),
    wallet(R.drawable.icon3d_wallet), folder(R.drawable.icon3d_folder), bell(R.drawable.icon3d_bell),
    document(R.drawable.icon3d_document), card(R.drawable.icon3d_card), megaphone(R.drawable.icon3d_megaphone),
    checklist(R.drawable.icon3d_checklist), gear(R.drawable.icon3d_gear), medical(R.drawable.icon3d_medical),
    swap(R.drawable.icon3d_swap), idcard(R.drawable.icon3d_idcard), certificate(R.drawable.icon3d_certificate),
    suitcase(R.drawable.icon3d_suitcase), pen(R.drawable.icon3d_pen), gift(R.drawable.icon3d_gift),
    star(R.drawable.icon3d_star), sun(R.drawable.icon3d_sun), person(R.drawable.icon3d_person),
    briefcase(R.drawable.icon3d_briefcase), phone(R.drawable.icon3d_phone), faceid(R.drawable.icon3d_faceid),
    headset(R.drawable.icon3d_headset), globe(R.drawable.icon3d_globe), contrast(R.drawable.icon3d_contrast),
    shield(R.drawable.icon3d_shield), eye(R.drawable.icon3d_eye), info(R.drawable.icon3d_info),
    logout(R.drawable.icon3d_logout), pin(R.drawable.icon3d_pin), wifi(R.drawable.icon3d_wifi),
    reset(R.drawable.icon3d_reset), speaker(R.drawable.icon3d_speaker), key(R.drawable.icon3d_key),
    eyeslash(R.drawable.icon3d_eyeslash);

    companion object {
        private val symbols: Map<String, EK3DKind> = mapOf(
            "clock" to clock, "clock.fill" to clock, "calendar" to calendar, "calendar.badge.clock" to calendar,
            "beach.umbrella" to umbrella, "beach.umbrella.fill" to umbrella, "wallet.bifold" to wallet, "folder" to folder,
            "bell" to bell, "doc.text" to document, "doc.text.fill" to document, "creditcard.fill" to card,
            "megaphone.fill" to megaphone, "checklist" to checklist, "gearshape.fill" to gear, "party.popper.fill" to gift,
            "star.fill" to star, "sun.max.fill" to sun, "globe" to globe, "circle.lefthalf.filled" to contrast,
            "lock.shield" to shield, "hand.raised" to eye, "hand.raised.fill" to eye, "headset" to headset, "info.circle" to info,
            "faceid" to faceid, "touchid" to faceid, "opticid" to faceid, "location" to pin, "wifi.exclamationmark" to wifi,
            "arrow.counterclockwise" to reset, "doc.text.plain" to document, "creditcard" to card, "megaphone" to megaphone,
            "speaker.wave.2" to speaker, "person.badge.key" to key, "key" to key, "eye.slash" to eyeslash,
            "arrow.left.arrow.right" to swap, "clock.arrow.circlepath" to clock,
        )
        private val glyphs: Map<EKGlyph, EK3DKind> = mapOf(
            EKGlyph.umbrella to umbrella, EKGlyph.medicalCase to medical, EKGlyph.timeBack to clock, EKGlyph.swap to swap,
            EKGlyph.idCard to idcard, EKGlyph.certificate to certificate, EKGlyph.suitcase to suitcase, EKGlyph.edit to pen,
            EKGlyph.person to person, EKGlyph.briefcase to briefcase, EKGlyph.phone to phone, EKGlyph.document to document,
            EKGlyph.wallet to wallet, EKGlyph.gear to gear, EKGlyph.headset to headset, EKGlyph.clock to clock,
            EKGlyph.calendar to calendar, EKGlyph.folder to folder, EKGlyph.bell to bell,
        )
        fun forSymbol(symbol: String): EK3DKind? = symbols[symbol]
        fun forGlyph(glyph: EKGlyph): EK3DKind? = glyphs[glyph]
    }
}

@Composable
fun EK3DIcon(kind: EK3DKind, size: Dp = 44.dp, modifier: Modifier = Modifier) {
    val painter = painterResource(kind.res)
    Box(modifier.size(size)) {
        // Soft drop shadow from the image's alpha, so it follows each icon's silhouette.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Image(
                painter, null,
                colorFilter = ColorFilter.tint(EKColor.logoBlueDeep),
                modifier = Modifier.fillMaxSize().offset(size * 0.02f, size * 0.08f).blur(size * 0.07f).alpha(0.28f),
            )
        }
        Image(painter, null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
}

/** 3D icon for an SF Symbol name when one exists, else the flat `EKSymbol`. */
@Composable
fun EKSymbol3DOrFlat(symbol: String, size: Dp, flatColor: Color = EKColor.logoBlue) {
    val kind = EK3DKind.forSymbol(symbol)
    if (kind != null) EK3DIcon(kind, size) else EKSymbol(symbol, size * 0.7f, flatColor)
}
