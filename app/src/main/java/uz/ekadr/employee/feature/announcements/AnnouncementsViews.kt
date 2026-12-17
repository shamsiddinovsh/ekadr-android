package uz.ekadr.employee.feature.announcements

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import uz.ekadr.employee.app.LocalContainer
import uz.ekadr.employee.core.components.*
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.navigation.DetailScreen
import uz.ekadr.employee.core.navigation.Route
import uz.ekadr.employee.core.util.EKFormat
import uz.ekadr.employee.data.model.Announcement
import uz.ekadr.employee.data.model.AnnouncementCategory
import uz.ekadr.employee.data.model.AppNotification
import uz.ekadr.employee.data.model.NotificationCategory
import uz.ekadr.employee.feature.auth.LoadState
import java.time.Instant

@Composable
fun AnnouncementCard(announcement: Announcement, modifier: Modifier = Modifier, compact: Boolean = false) {
    val a = announcement
    Column(
        modifier.fillMaxWidth().then(if (compact) Modifier.heightIn(min = 150.dp) else Modifier)
            .ekCard(padding = EKSpacing.sm + 2.dp, radius = EKRadius.md).semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(EKSpacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
            val k = EK3DKind.forSymbol(a.category.icon)
            if (k != null) EK3DIcon(k, 36.dp) else IconTile(a.category.icon, tone = a.category.tone, size = 32.dp)
            StatusBadge(a.category.title, tone = a.category.tone)
            Spacer(Modifier.weight(1f))
            if (a.isPinned) SFIcon("pin.fill", 14.dp, EKColor.textTertiary)
            if (!a.isRead) Box(Modifier.size(8.dp).background(EKColor.brandBlue, CircleShape))
        }
        Text(a.title, style = EKFont.subheadlineMedium, color = EKColor.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(a.summary, style = EKFont.footnote, color = EKColor.textSecondary, maxLines = if (compact) 2 else 3, overflow = TextOverflow.Ellipsis)
        if (compact) Spacer(Modifier.weight(1f, fill = false))
        val event = a.eventDate
        if (event != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                SFIcon("calendar.badge.clock", 14.dp, EKColor.teal)
                Text(EKFormat.dateTime(event), style = EKFont.captionMedium, color = EKColor.teal)
            }
        } else {
            Text(EKFormat.relative(a.publishedAt), style = EKFont.caption, color = EKColor.textTertiary)
        }
    }
}

private enum class AnnFilter { all, unread, events }

@Composable
fun AnnouncementsView(onBack: () -> Unit) {
    val c = LocalContainer.current
    val store = c.announcements
    var filter by remember { mutableStateOf(AnnFilter.all) }
    LaunchedEffect(Unit) { store.load() }
    val list = when (filter) {
        AnnFilter.all -> store.items
        AnnFilter.unread -> store.items.filter { !it.isRead }
        AnnFilter.events -> store.items.filter { it.category == AnnouncementCategory.event }
    }
    EKScreen(L("announcements.title"), onBack, contentPadding = PaddingValues(vertical = EKSpacing.md), spacing = EKSpacing.md) {
        FilterChips(AnnFilter.entries, filter, { filter = it }, { L("announcements.filter.${it.name}") }, count = { if (it == AnnFilter.unread) store.unreadCount else null })
        Column(Modifier.padding(horizontal = EKSpacing.page), verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            AsyncContent(store.state, { store.load(true) }) {
                if (list.isEmpty()) EmptyStateView("megaphone", L("announcements.empty"))
                else list.forEach { a ->
                    AnnouncementCard(a, Modifier.ekPressable(scale = 0.99f) { c.router.push(Route.AnnouncementDetail(a.id)) })
                }
            }
        }
    }
}

@Composable
fun AnnouncementDetailView(id: String, onBack: () -> Unit) {
    val c = LocalContainer.current
    val store = c.announcements
    val scope = rememberCoroutineScope()
    LaunchedEffect(id) { store.load(); store.markRead(id) }
    DetailScreen(L("announcements.detail.title"), store.item(id), store.state == LoadState.Loaded, onBack) { a ->
        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            StatusBadge(a.category.title, tone = a.category.tone, icon = a.category.icon)
            Text(a.title, style = EKFont.title, color = EKColor.textPrimary)
            Text("${a.author} · ${EKFormat.relative(a.publishedAt)}", style = EKFont.footnote, color = EKColor.textSecondary)
        }
        a.eventDate?.let { event ->
            Column(Modifier.fillMaxWidth().ekCard(background = EKColor.lightTeal.copy(alpha = 0.6f))) {
                InfoRow(L("announcements.event.date"), EKFormat.dateTime(event), icon = "calendar")
                a.location?.let { loc ->
                    HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
                    InfoRow(L("announcements.event.location"), loc, icon = "mappin.and.ellipse")
                }
            }
        }
        Text(a.body, style = EKFont.body.copy(lineHeight = 26.sp), color = EKColor.textPrimary)
        val event = a.eventDate
        if (event != null && event > Instant.now()) {
            if (a.isAttending) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SFIcon("checkmark.seal.fill", 18.dp, EKColor.success)
                    Text(L("announcements.rsvp.confirmed"), style = EKFont.subheadlineMedium, color = EKColor.success)
                }
                SecondaryButton(L("announcements.rsvp.cancel"), icon = "xmark", kind = SecondaryKind.outline, tint = EKColor.textSecondary, isLoading = store.updatingRSVP) {
                    scope.launch { store.setAttending(a.id, false) }
                }
            } else {
                PrimaryButton(L("announcements.rsvp"), Modifier.testTag("rsvp"), icon = "hand.raised.fill", kind = PrimaryKind.teal, isLoading = store.updatingRSVP) {
                    scope.launch { store.setAttending(a.id, true) }
                }
            }
        }
    }
}

// MARK: - Notifications

private enum class NotifFilter { all, unread, attendance, requests, payroll, news }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsView(onBack: () -> Unit) {
    val c = LocalContainer.current
    val store = c.notifications
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf(NotifFilter.all) }
    LaunchedEffect(Unit) { store.load() }
    val list = store.items.filter { n ->
        when (filter) {
            NotifFilter.all -> true
            NotifFilter.unread -> !n.isRead
            NotifFilter.attendance -> n.category == NotificationCategory.attendance
            NotifFilter.requests -> n.category == NotificationCategory.requests
            NotifFilter.payroll -> n.category == NotificationCategory.payroll
            NotifFilter.news -> n.category == NotificationCategory.news
        }
    }
    EKScreen(
        L("notifications.title"), onBack, scrollable = false,
        actions = {
            val canMark = store.unreadCount > 0
            Box(
                Modifier.size(44.dp).testTag("markAllRead")
                    .clickable(enabled = canMark) { scope.launch { store.markAllRead() } }
                    .semantics { contentDescription = L("notifications.markAllRead") },
                contentAlignment = Alignment.Center,
            ) { EKSymbol("checkmark.circle", 24.dp, if (canMark) EKColor.brandBlue else EKColor.textTertiary) }
        },
    ) {
        val reserve = LocalBottomBarReserve.current
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = EKSpacing.md, bottom = EKSpacing.xl + reserve), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChips(NotifFilter.entries, filter, { filter = it }, { L("notifications.filter.${it.name}") }, count = { if (it == NotifFilter.unread) store.unreadCount else null })
            }
            when (val st = store.state) {
                LoadState.Idle, LoadState.Loading -> item { LoadingView(Modifier.padding(horizontal = EKSpacing.page)) }
                is LoadState.Failed -> item { ErrorStateView(st.message) { scope.launch { store.load(true) } } }
                LoadState.Loaded -> {
                    if (list.isEmpty()) item {
                        EmptyStateView("bell.slash", L(if (filter == NotifFilter.unread) "notifications.empty.unread" else "notifications.empty.all"), message = L("notifications.empty.message"))
                    } else {
                        items(list, key = { it.id }) { n -> SwipeableNotification(n) }
                        item {
                            Text(L("notifications.swipeHint"), style = EKFont.caption, color = EKColor.textTertiary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableNotification(n: AppNotification) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
        when (v) {
            SwipeToDismissBoxValue.StartToEnd -> { scope.launch { c.notifications.setRead(n.id, !n.isRead) }; false }
            SwipeToDismissBoxValue.EndToStart -> { scope.launch { c.notifications.delete(n.id) }; true }
            else -> false
        }
    })
    SwipeToDismissBox(
        state,
        modifier = Modifier.padding(horizontal = EKSpacing.page),
        backgroundContent = {
            val dir = state.dismissDirection
            val (bg, icon, label) = if (dir == SwipeToDismissBoxValue.EndToStart) Triple(EKColor.error, "trash", L("common.delete"))
            else Triple(EKColor.brandBlue, if (n.isRead) "envelope.badge" else "envelope.open", if (n.isRead) L("notifications.markUnread") else L("notifications.markRead"))
            Row(
                Modifier.fillMaxSize().background(bg, RoundedCornerShape(14.dp)).padding(horizontal = 20.dp),
                horizontalArrangement = if (dir == SwipeToDismissBoxValue.EndToStart) Arrangement.End else Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    SFIcon(icon, 22.dp, androidx.compose.ui.graphics.Color.White)
                    Text(label, fontSize = 12.sp, color = androidx.compose.ui.graphics.Color.White)
                }
            }
        },
    ) {
        NotificationCard(n, Modifier.ekPressable(scale = 0.99f) { c.router.push(Route.NotificationDetail(n.id)) })
    }
}

@Composable
fun NotificationDetailView(id: String, onBack: () -> Unit) {
    val c = LocalContainer.current
    val store = c.notifications
    val scope = rememberCoroutineScope()
    LaunchedEffect(id) { store.setRead(id, true) }
    DetailScreen(L("notifications.detail.title"), store.item(id), true, onBack) { n ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            IconTile(n.category.icon, tone = n.category.tone, size = 52.dp)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusBadge(n.category.title, tone = n.category.tone)
                Text(EKFormat.relative(n.date), style = EKFont.footnote, color = EKColor.textSecondary)
            }
        }
        Text(n.title, style = EKFont.title3, color = EKColor.textPrimary)
        Text(n.message, style = EKFont.body.copy(lineHeight = 25.sp), color = EKColor.textPrimary)
        n.link?.let { link -> PrimaryButton(L("notifications.open"), Modifier.testTag("openNotificationLink"), icon = "arrow.right") { c.router.open(link) } }
        SecondaryButton(L("notifications.markUnread"), icon = "envelope.badge", kind = SecondaryKind.plain) {
            scope.launch { store.setRead(n.id, false); c.router.pop() }
        }
    }
}
