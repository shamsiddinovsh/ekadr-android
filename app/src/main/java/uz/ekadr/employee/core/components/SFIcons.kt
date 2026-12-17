package uz.ekadr.employee.core.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * SF Symbol name → Material icon. The iOS code (and therefore the shared models / views) refers to icons by SF
 * Symbol name; on Android the closest Material Symbol stands in. ".fill" names get the filled (rounded) style,
 * the rest the outlined style — matching the iOS "linear" icon look.
 */
object SFIcons {
    private val O = Icons.Outlined
    private val R = Icons.Rounded

    /** base name (without ".fill") → (outlined, filled). */
    private val map: Map<String, Pair<ImageVector, ImageVector>> by lazy {
        mapOf(
            "airplane" to (O.Flight to R.Flight),
            "trash" to (O.Delete to R.Delete),
            "square" to (O.CheckBoxOutlineBlank to R.CheckBoxOutlineBlank),
            "location.fill" to (O.LocationOn to R.LocationOn),
            "arrow.clockwise" to (O.Refresh to R.Refresh),
            "arrow.counterclockwise" to (O.History to R.History),
            "arrow.down" to (O.ArrowDownward to R.ArrowDownward),
            "arrow.down.circle" to (O.ArrowCircleDown to R.ArrowCircleDown),
            "arrow.left" to (Icons.AutoMirrored.Outlined.ArrowBack to Icons.AutoMirrored.Rounded.ArrowBack),
            "arrow.left.arrow.right" to (O.SwapHoriz to R.SwapHoriz),
            "arrow.right" to (Icons.AutoMirrored.Outlined.ArrowForward to Icons.AutoMirrored.Rounded.ArrowForward),
            "arrow.right.circle" to (O.ArrowCircleRight to R.ArrowCircleRight),
            "arrow.up" to (O.ArrowUpward to R.ArrowUpward),
            "arrow.up.right" to (O.NorthEast to R.NorthEast),
            "arrow.up.arrow.down" to (O.SwapVert to R.SwapVert),
            "arrow.up.circle" to (O.ArrowCircleUp to R.ArrowCircleUp),
            "arrow.uturn.backward" to (Icons.AutoMirrored.Outlined.Undo to Icons.AutoMirrored.Rounded.Undo),
            "arrow.uturn.backward.circle" to (Icons.AutoMirrored.Outlined.Undo to Icons.AutoMirrored.Rounded.Undo),
            "banknote" to (O.Payments to R.Payments),
            "beach.umbrella" to (O.BeachAccess to R.BeachAccess),
            "bell" to (O.Notifications to R.Notifications),
            "bell.slash" to (O.NotificationsOff to R.NotificationsOff),
            "bolt" to (O.Bolt to R.Bolt),
            "briefcase" to (O.Work to R.Work),
            "building.2" to (O.Business to R.Business),
            "building.columns" to (O.AccountBalance to R.AccountBalance),
            "bus" to (O.DirectionsBus to R.DirectionsBus),
            "calendar" to (O.CalendarMonth to R.CalendarMonth),
            "calendar.badge.checkmark" to (O.EventAvailable to R.EventAvailable),
            "calendar.badge.clock" to (O.Schedule to R.Schedule),
            "calendar.badge.exclamationmark" to (O.EventBusy to R.EventBusy),
            "calendar.badge.minus" to (O.EventBusy to R.EventBusy),
            "camera" to (O.PhotoCamera to R.PhotoCamera),
            "camera.badge.ellipsis" to (O.CameraAlt to R.CameraAlt),
            "car" to (O.DirectionsCar to R.DirectionsCar),
            "checklist" to (Icons.AutoMirrored.Outlined.FactCheck to Icons.AutoMirrored.Rounded.FactCheck),
            "checkmark" to (O.Check to R.Check),
            "checkmark.circle" to (O.CheckCircle to R.CheckCircle),
            "checkmark.seal" to (O.Verified to R.Verified),
            "checkmark.shield" to (O.VerifiedUser to R.VerifiedUser),
            "checkmark.square" to (O.CheckBox to R.CheckBox),
            "chevron.down" to (O.KeyboardArrowDown to R.KeyboardArrowDown),
            "chevron.left" to (Icons.AutoMirrored.Outlined.KeyboardArrowLeft to Icons.AutoMirrored.Rounded.KeyboardArrowLeft),
            "chevron.right" to (Icons.AutoMirrored.Outlined.KeyboardArrowRight to Icons.AutoMirrored.Rounded.KeyboardArrowRight),
            "circle" to (O.Circle to R.Circle),
            "circle.lefthalf" to (O.Contrast to R.Contrast),
            "circle.lefthalf.filled" to (O.Contrast to R.Contrast),
            "clock" to (O.Schedule to R.Schedule),
            "clock.arrow.circlepath" to (O.History to R.History),
            "clock.badge" to (O.Schedule to R.Schedule),
            "clock.badge.checkmark" to (O.AlarmOn to R.AlarmOn),
            "clock.badge.exclamationmark" to (O.AccessAlarm to R.AccessAlarm),
            "creditcard" to (O.CreditCard to R.CreditCard),
            "cross.case" to (O.MedicalServices to R.MedicalServices),
            "cup.and.saucer" to (O.Coffee to R.Coffee),
            "doc" to (O.Description to R.Description),
            "doc.badge.ellipsis" to (O.PendingActions to R.PendingActions),
            "doc.plaintext" to (O.Article to R.Article),
            "doc.richtext" to (O.Article to R.Article),
            "doc.text" to (O.Description to R.Description),
            "doc.text.magnifyingglass" to (O.FindInPage to R.FindInPage),
            "doc.text.plain" to (O.Description to R.Description),
            "envelope" to (O.Email to R.Email),
            "envelope.badge" to (O.MarkEmailUnread to R.MarkEmailUnread),
            "envelope.open" to (O.Drafts to R.Drafts),
            "exclamationmark" to (O.PriorityHigh to R.PriorityHigh),
            "exclamationmark.circle" to (O.ErrorOutline to R.Error),
            "exclamationmark.octagon" to (O.Report to R.Report),
            "exclamationmark.triangle" to (O.WarningAmber to R.Warning),
            "eye" to (O.Visibility to R.Visibility),
            "eye.slash" to (O.VisibilityOff to R.VisibilityOff),
            "faceid" to (O.Face to R.Face),
            "figure.2.and.child.holdinghands" to (O.FamilyRestroom to R.FamilyRestroom),
            "flag" to (O.Flag to R.Flag),
            "folder" to (O.Folder to R.Folder),
            "gear" to (O.Settings to R.Settings),
            "gearshape" to (O.Settings to R.Settings),
            "gift" to (O.CardGiftcard to R.CardGiftcard),
            "globe" to (O.Language to R.Language),
            "graduationcap" to (O.School to R.School),
            "hand.raised" to (O.PanTool to R.PanTool),
            "hand.raised.slash" to (O.DoNotTouch to R.DoNotTouch),
            "headset" to (O.HeadsetMic to R.HeadsetMic),
            "hourglass" to (O.HourglassEmpty to R.HourglassFull),
            "house" to (O.Home to R.Home),
            "info.circle" to (O.Info to R.Info),
            "key" to (O.Key to R.Key),
            "key.horizontal" to (O.VpnKey to R.VpnKey),
            "location" to (O.NearMe to R.NearMe),
            "location.circle" to (O.MyLocation to R.MyLocation),
            "lock" to (O.Lock to R.Lock),
            "lock.rotation" to (O.LockReset to R.LockReset),
            "lock.shield" to (O.Security to R.Security),
            "magnifyingglass" to (O.Search to R.Search),
            "mappin" to (O.Place to R.Place),
            "mappin.and.ellipse" to (O.Place to R.Place),
            "megaphone" to (O.Campaign to R.Campaign),
            "message.badge.filled" to (O.MarkChatUnread to R.MarkChatUnread),
            "minus" to (O.Remove to R.Remove),
            "minus.circle" to (O.RemoveCircleOutline to R.RemoveCircle),
            "moon" to (O.DarkMode to R.DarkMode),
            "moon.zzz" to (O.Bedtime to R.Bedtime),
            "opticid" to (O.RemoveRedEye to R.RemoveRedEye),
            "paperclip" to (O.AttachFile to R.AttachFile),
            "paperplane" to (Icons.AutoMirrored.Outlined.Send to Icons.AutoMirrored.Rounded.Send),
            "party.popper" to (O.Celebration to R.Celebration),
            "pencil" to (O.Edit to R.Edit),
            "person" to (O.Person to R.Person),
            "person.2" to (O.People to R.People),
            "person.3" to (O.Groups to R.Groups),
            "person.badge.clock" to (O.ManageHistory to R.ManageHistory),
            "person.badge.key" to (O.AdminPanelSettings to R.AdminPanelSettings),
            "person.crop.circle" to (O.AccountCircle to R.AccountCircle),
            "person.crop.rectangle" to (O.Badge to R.Badge),
            "person.crop.square" to (O.AccountBox to R.AccountBox),
            "person.text.rectangle" to (O.Badge to R.Badge),
            "phone" to (O.Phone to R.Phone),
            "phone.badge.waveform" to (O.PhoneInTalk to R.PhoneInTalk),
            "photo" to (O.Image to R.Image),
            "pin" to (O.PushPin to R.PushPin),
            "play" to (O.PlayArrow to R.PlayArrow),
            "play.circle" to (O.PlayCircle to R.PlayCircle),
            "plus" to (O.Add to R.Add),
            "plus.circle" to (O.AddCircleOutline to R.AddCircle),
            "questionmark.folder" to (O.FolderOff to R.FolderOff),
            "rectangle.portrait.and.arrow.right" to (Icons.AutoMirrored.Outlined.Logout to Icons.AutoMirrored.Rounded.Logout),
            "shield.lefthalf.filled" to (O.Shield to R.Shield),
            "signature" to (O.Draw to R.Draw),
            "slash.circle" to (O.Block to R.Block),
            "sparkles" to (O.AutoAwesome to R.AutoAwesome),
            "speaker.wave.2" to (Icons.AutoMirrored.Outlined.VolumeUp to Icons.AutoMirrored.Rounded.VolumeUp),
            "square.and.arrow.down" to (O.Download to R.Download),
            "square.and.arrow.up" to (O.IosShare to R.IosShare),
            "square.and.pencil" to (O.EditNote to R.EditNote),
            "star" to (O.StarOutline to R.Star),
            "star.circle" to (O.Stars to R.Stars),
            "stop" to (O.Stop to R.Stop),
            "sun.max" to (O.WbSunny to R.WbSunny),
            "text.bubble" to (O.Comment to R.Comment),
            "text.cursor" to (O.TextFields to R.TextFields),
            "touchid" to (O.Fingerprint to R.Fingerprint),
            "tram" to (O.Tram to R.Tram),
            "tray" to (O.Inbox to R.Inbox),
            "wallet.bifold" to (O.AccountBalanceWallet to R.AccountBalanceWallet),
            "wifi.exclamationmark" to (O.WifiOff to R.WifiOff),
            "xmark" to (O.Close to R.Close),
            "face.smiling" to (O.SentimentSatisfied to R.SentimentSatisfied),
            "arrow.turn.up.left" to (O.TurnLeft to R.TurnLeft),
            "arrow.turn.up.right" to (O.TurnRight to R.TurnRight),
            "camera.viewfinder" to (O.CenterFocusWeak to R.CenterFocusWeak),
            "video.slash" to (O.VideocamOff to R.VideocamOff),
            "xmark.circle" to (O.Cancel to R.Cancel),
            "xmark.octagon" to (O.Dangerous to R.Dangerous),
        )
    }

    private val fillSuffix = Regex("""\.fill(?=\.|$)""")

    fun vector(name: String): ImageVector {
        // ".fill" picks the filled variant; names such as "circle.lefthalf.filled" are mapped as they are
        // (stripping ".fill" from them used to leave "circle.lefthalfed" and fall back to a plain circle).
        val filled = fillSuffix.containsMatchIn(name) || name.endsWith(".filled")
        map[name]?.let { return if (filled) it.second else it.first }
        val base = name.replace(fillSuffix, "")
        val pair = map[base] ?: map[base.substringBeforeLast('.', base)] ?: (O.Circle to R.Circle)
        return if (filled) pair.second else pair.first
    }
}

/** A Material stand-in for an SF Symbol name. */
@Composable
fun SFIcon(name: String, size: Dp = 20.dp, color: Color = EKColor.textPrimary, modifier: Modifier = Modifier) {
    Icon(SFIcons.vector(name), contentDescription = null, tint = color, modifier = modifier.size(size))
}

/** Hand-drawn glyph when one exists for the symbol, otherwise its Material stand-in (iOS `EKSymbol`). */
@Composable
fun EKSymbol(name: String, size: Dp = 20.dp, color: Color = EKColor.textPrimary, lineWidth: Float = 1.6f, modifier: Modifier = Modifier) {
    val glyph = EKGlyph.forSymbol(name)
    if (glyph != null) {
        EKGlyphView(glyph, size, color, lineWidth, modifier)
    } else {
        Box(modifier.size(size), contentAlignment = Alignment.Center) { SFIcon(name, size * 0.86f, color) }
    }
}
