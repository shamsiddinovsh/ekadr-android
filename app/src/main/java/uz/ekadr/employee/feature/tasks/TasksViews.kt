package uz.ekadr.employee.feature.tasks

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uz.ekadr.employee.app.LocalContainer
import uz.ekadr.employee.core.components.*
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.navigation.MissingItemView
import uz.ekadr.employee.core.navigation.Route
import uz.ekadr.employee.core.util.*
import uz.ekadr.employee.data.model.*
import uz.ekadr.employee.feature.auth.LoadState

@Composable
fun TaskRow(task: EmployeeTask, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
        SFIcon(
            when (task.status) { TaskStatus.done -> "checkmark.circle.fill"; TaskStatus.inProgress -> "circle.lefthalf.filled"; else -> "circle" }, 22.dp,
            when (task.status) { TaskStatus.done -> EKColor.success; TaskStatus.inProgress -> EKColor.brandBlue; else -> EKColor.textTertiary },
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                task.title, style = EKFont.subheadlineMedium, maxLines = 2,
                color = if (task.status == TaskStatus.done) EKColor.textSecondary else EKColor.textPrimary,
                textDecoration = if (task.status == TaskStatus.done) TextDecoration.LineThrough else null,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                val col = if (task.isOverdue) EKColor.error else EKColor.textSecondary
                SFIcon("calendar", 12.dp, col)
                Text(EKFormat.relative(task.dueDate), style = EKFont.caption, color = col)
                if (task.isOverdue) Text(L("tasks.overdue"), style = EKFont.captionMedium, color = EKColor.error)
            }
        }
        StatusBadge(task.priority.title, tone = task.priority.tone)
    }
}

private enum class TaskFilter { open, done, all }
private enum class TaskSort { dueDate, priority }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksView(onBack: () -> Unit) {
    val c = LocalContainer.current
    val store = c.tasks
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf(TaskFilter.open) }
    var sort by remember { mutableStateOf(TaskSort.dueDate) }
    var menu by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { store.load() }
    val base = when (filter) {
        TaskFilter.open -> store.tasks.filter { it.status != TaskStatus.done }
        TaskFilter.done -> store.tasks.filter { it.status == TaskStatus.done }
        TaskFilter.all -> store.tasks
    }
    val list = when (sort) {
        TaskSort.dueDate -> base.sortedBy { it.dueDate }
        TaskSort.priority -> base.sortedWith(compareBy({ it.priority.rank }, { it.dueDate }))
    }
    EKScreen(
        L("tasks.title"), onBack, scrollable = false, contentPadding = PaddingValues(0.dp),
        actions = {
            Box {
                NavIcon("arrow.up.arrow.down", L("common.sort")) { menu = true }
                DropdownMenu(menu, { menu = false }, containerColor = EKColor.surface) {
                    TaskSort.entries.forEach { s ->
                        DropdownMenuItem(
                            { Text(L("tasks.sort.${s.name}"), color = EKColor.textPrimary) }, { sort = s; menu = false },
                            trailingIcon = if (sort == s) ({ SFIcon("checkmark", 16.dp, EKColor.brandBlue) }) else null,
                        )
                    }
                }
            }
        },
    ) {
        PullToRefreshBox(refreshing, { scope.launch { refreshing = true; store.load(true); refreshing = false } }, Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = EKSpacing.page).padding(top = EKSpacing.md, bottom = EKSpacing.xl + LocalBottomBarReserve.current),
                verticalArrangement = Arrangement.spacedBy(EKSpacing.md),
            ) {
                EKSegmentedControl(TaskFilter.entries, filter, { filter = it }, { L("tasks.filter.${it.name}") })
                AsyncContent(store.state, { store.load(true) }) {
                    if (list.isEmpty()) {
                        EmptyStateView("checklist", L(if (filter == TaskFilter.done) "tasks.empty.done" else "tasks.empty.open"), message = L("tasks.empty.message"))
                    } else Column(Modifier.fillMaxWidth().ekCard(padding = EKSpacing.sm)) {
                        list.forEachIndexed { i, t ->
                            TaskRow(t, Modifier.ekPressable(scale = 0.99f) { c.router.push(Route.TaskDetail(t.id)) })
                            if (i < list.size - 1) HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TaskDetailView(id: String, onBack: () -> Unit) {
    val c = LocalContainer.current
    val store = c.tasks
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { store.load() }
    val t = store.task(id)
    if (t == null) {
        EKScreen(L("tasks.detail.title"), onBack, scrollable = false) { if (store.state != LoadState.Loaded) LoadingView() else MissingItemView() }
        return
    }
    EKScreen(L("tasks.detail.title"), onBack) {
        Column(Modifier.fillMaxWidth().ekCard(), verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            Row(horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
                StatusBadge(t.status.title, Modifier.testTag("taskStatus"), tone = t.status.tone)
                StatusBadge(L("tasks.priorityLabel", t.priority.title), tone = t.priority.tone, icon = "flag.fill")
                if (t.isOverdue) StatusBadge(L("tasks.overdue"), tone = BadgeTone.error)
            }
            Text(t.title, style = EKFont.title3, color = EKColor.textPrimary)
            Text(t.details, style = EKFont.body, color = EKColor.textSecondary)
        }
        Column(Modifier.fillMaxWidth().ekCard(padding = EKSpacing.md)) {
            InfoRow(L("tasks.field.due"), EKFormat.dateTime(t.dueDate), icon = "calendar", valueColor = if (t.isOverdue) EKColor.error else EKColor.textPrimary)
            HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
            InfoRow(L("tasks.field.assignedBy"), t.assignedBy, icon = "person")
            HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
            InfoRow(L("tasks.field.created"), EKFormat.shortDate(t.createdAt), icon = "clock")
            t.completedAt?.let {
                HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
                InfoRow(L("tasks.field.completed"), EKFormat.dateTime(it), icon = "checkmark.circle", valueColor = EKColor.success)
            }
        }
        if (t.checklist.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionHeader(L("tasks.checklist"), Modifier.weight(1f))
                    Text(EKFormat.percent(t.progress), style = EKFont.subheadlineMedium, color = EKColor.teal)
                }
                LinearProgressIndicator(
                    progress = { t.progress.toFloat() }, Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = EKColor.teal, trackColor = EKColor.surfaceMuted, gapSize = 0.dp, drawStopIndicator = {},
                )
                Column(Modifier.fillMaxWidth().ekCard(padding = EKSpacing.sm)) {
                    t.checklist.forEach { item ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 44.dp)
                                .ekPressable(enabled = t.status != TaskStatus.done, scale = 1f) { Haptics.selection(); scope.launch { store.toggleChecklist(t.id, item.id) } }
                                .semantics { selected = item.isDone },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm),
                        ) {
                            SFIcon(if (item.isDone) "checkmark.square.fill" else "square", 20.dp, if (item.isDone) EKColor.teal else EKColor.textTertiary)
                            Text(
                                item.title, style = EKFont.body, color = if (item.isDone) EKColor.textSecondary else EKColor.textPrimary,
                                textDecoration = if (item.isDone) TextDecoration.LineThrough else null,
                            )
                        }
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
            when (t.status) {
                TaskStatus.todo -> {
                    PrimaryButton(L("tasks.action.start"), icon = "play.fill") { scope.launch { store.setStatus(t.id, TaskStatus.inProgress) } }
                    SecondaryButton(L("tasks.action.complete"), icon = "checkmark", kind = SecondaryKind.tonal, tint = EKColor.success) { scope.launch { store.setStatus(t.id, TaskStatus.done) } }
                }
                TaskStatus.inProgress -> PrimaryButton(L("tasks.action.complete"), Modifier.testTag("completeTask"), icon = "checkmark", kind = PrimaryKind.teal) {
                    scope.launch { store.setStatus(t.id, TaskStatus.done) }
                }
                TaskStatus.done -> SecondaryButton(L("tasks.action.reopen"), icon = "arrow.uturn.backward", kind = SecondaryKind.tonal) { scope.launch { store.setStatus(t.id, TaskStatus.inProgress) } }
            }
            t.relatedDocumentId?.let { doc -> SecondaryButton(L("tasks.openDocument"), icon = "doc.text", kind = SecondaryKind.plain) { c.router.push(Route.DocumentDetail(doc)) } }
        }
    }
}
