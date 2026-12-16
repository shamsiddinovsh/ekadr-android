package uz.ekadr.employee.feature.notifications

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import uz.ekadr.employee.core.components.ToastCenter
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.network.userMessage
import uz.ekadr.employee.core.util.Biometrics
import uz.ekadr.employee.core.util.EKFormat
import uz.ekadr.employee.core.util.year
import uz.ekadr.employee.data.Preferences
import uz.ekadr.employee.data.model.Announcement
import uz.ekadr.employee.data.model.AppNotification
import uz.ekadr.employee.data.model.DocumentStatus
import uz.ekadr.employee.data.model.EmployeeDocument
import uz.ekadr.employee.data.model.EmployeeTask
import uz.ekadr.employee.data.model.PayItemCategory
import uz.ekadr.employee.data.model.Payslip
import uz.ekadr.employee.data.model.PayslipStatus
import uz.ekadr.employee.data.model.SalaryInfo
import uz.ekadr.employee.data.model.TaskStatus
import uz.ekadr.employee.data.repo.AnnouncementRepository
import uz.ekadr.employee.data.repo.DocumentRepository
import uz.ekadr.employee.data.repo.NotificationRepository
import uz.ekadr.employee.data.repo.PayrollRepository
import uz.ekadr.employee.data.repo.TaskRepository
import uz.ekadr.employee.feature.auth.LoadState
import java.time.Instant

// Stores for HR information domains. Each one owns its loading state and calls only its repository.

private fun Exception.rethrowIfCancelled() { if (this is kotlinx.coroutines.CancellationException) throw this }

class NotificationsStore(private val repository: NotificationRepository, private val toasts: ToastCenter, private val scope: CoroutineScope) {
    var items by mutableStateOf<List<AppNotification>>(emptyList())
        private set
    var state by mutableStateOf<LoadState>(LoadState.Idle)
    fun clear() { items = emptyList(); state = LoadState.Idle }

    val unreadCount: Int get() = items.count { !it.isRead }

    suspend fun load(force: Boolean = false) {
        if (state == LoadState.Loaded && !force) return
        if (items.isEmpty()) state = LoadState.Loading
        try {
            items = repository.fetchNotifications()
            state = LoadState.Loaded
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            if (items.isEmpty()) state = LoadState.Failed(e.userMessage)
        }
    }

    /** Refresh after another domain created a notification (no spinner, errors ignored). */
    fun refreshSilently() {
        scope.launch { runCatching { repository.fetchNotifications() }.getOrNull()?.let { items = it; state = LoadState.Loaded } }
    }

    fun item(id: String): AppNotification? = items.firstOrNull { it.id == id }

    suspend fun setRead(id: String, read: Boolean = true) {
        val i = items.indexOfFirst { it.id == id }
        if (i < 0 || items[i].isRead == read) return
        items = items.map { if (it.id == id) it.copy(isRead = read) else it }
        repository.setRead(listOf(id), read)
    }

    suspend fun markAllRead() {
        val ids = items.filter { !it.isRead }.map { it.id }
        if (ids.isEmpty()) return
        items = items.map { it.copy(isRead = true) }
        repository.setRead(ids, true)
        toasts.success(L("notifications.toast.allRead"))
    }

    suspend fun delete(id: String) {
        items = items.filterNot { it.id == id }
        repository.delete(id)
    }
}

class PayrollStore(private val repository: PayrollRepository, private val preferences: Preferences) {
    var salary by mutableStateOf<SalaryInfo?>(null)
        private set
    var payslips by mutableStateOf<List<Payslip>>(emptyList())
        private set
    var state by mutableStateOf<LoadState>(LoadState.Idle)
    /** Amounts are hidden until the employee reveals them (sensitive data). */
    var isRevealed by mutableStateOf(!preferences.hideSalary)

    fun clear() { salary = null; payslips = emptyList(); state = LoadState.Idle; isRevealed = false }

    suspend fun load(force: Boolean = false) {
        if (state == LoadState.Loaded && !force) return
        if (payslips.isEmpty()) state = LoadState.Loading
        try {
            coroutineScope {
                val s = async { repository.fetchSalaryInfo() }
                val p = async { repository.fetchPayslips() }
                salary = s.await()
                payslips = p.await()
            }
            state = LoadState.Loaded
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            if (payslips.isEmpty()) state = LoadState.Failed(e.userMessage)
        }
    }

    fun payslip(id: String): Payslip? = payslips.firstOrNull { it.id == id }
    val latestPaid: Payslip? get() = payslips.firstOrNull { it.status == PayslipStatus.paid }
    val current: Payslip? get() = payslips.firstOrNull()

    fun yearTotal(category: PayItemCategory): Double {
        val year = Instant.now().year
        return payslips.filter { it.period.year == year }.sumOf { it.total(category) }
    }

    val yearDeductions: Double
        get() {
            val year = Instant.now().year
            return payslips.filter { it.period.year == year }.sumOf { it.totalDeductions }
        }

    /** Reveals amounts; asks for biometrics first when biometric security is on. */
    suspend fun toggleReveal() {
        if (isRevealed) { isRevealed = false; return }
        isRevealed = if (preferences.biometricEnabled && Biometrics.isAvailable) {
            Biometrics.authenticate(L("biometric.reason.salary"))
        } else true
    }

    fun amount(value: Double): String = if (isRevealed) EKFormat.money(value) else "••• ••• ${L("currency.uzs")}"
}

class DocumentsStore(private val repository: DocumentRepository, private val toasts: ToastCenter) {
    var documents by mutableStateOf<List<EmployeeDocument>>(emptyList())
        private set
    var state by mutableStateOf<LoadState>(LoadState.Idle)
    var acknowledging by mutableStateOf<String?>(null)
        private set

    fun clear() { documents = emptyList(); state = LoadState.Idle }

    suspend fun load(force: Boolean = false) {
        if (state == LoadState.Loaded && !force) return
        if (documents.isEmpty()) state = LoadState.Loading
        try {
            documents = repository.fetchDocuments()
            state = LoadState.Loaded
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            if (documents.isEmpty()) state = LoadState.Failed(e.userMessage)
        }
    }

    fun document(id: String): EmployeeDocument? = documents.firstOrNull { it.id == id }
    val pendingCount: Int get() = documents.count { it.status == DocumentStatus.pendingSignature }

    suspend fun markSeen(id: String) {
        val d = document(id) ?: return
        if (!d.isNew) return
        documents = documents.map { if (it.id == id) it.copy(isNew = false) else it }
        repository.markSeen(id)
    }

    suspend fun acknowledge(id: String) {
        acknowledging = id
        try {
            val d = repository.acknowledge(id)
            documents = documents.map { if (it.id == id) d else it }
            toasts.success(L("documents.toast.acknowledged"))
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            toasts.error(e)
        } finally {
            acknowledging = null
        }
    }
}

class TasksStore(private val repository: TaskRepository, private val toasts: ToastCenter) {
    var tasks by mutableStateOf<List<EmployeeTask>>(emptyList())
        private set
    var state by mutableStateOf<LoadState>(LoadState.Idle)
    fun clear() { tasks = emptyList(); state = LoadState.Idle }

    suspend fun load(force: Boolean = false) {
        if (state == LoadState.Loaded && !force) return
        if (tasks.isEmpty()) state = LoadState.Loading
        try {
            tasks = repository.fetchTasks()
            state = LoadState.Loaded
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            if (tasks.isEmpty()) state = LoadState.Failed(e.userMessage)
        }
    }

    fun task(id: String): EmployeeTask? = tasks.firstOrNull { it.id == id }

    val open: List<EmployeeTask>
        get() = tasks.filter { it.status != TaskStatus.done }.sortedWith(compareBy<EmployeeTask> { it.dueDate }.thenBy { it.priority.rank })

    suspend fun setStatus(id: String, status: TaskStatus) {
        var t = task(id) ?: return
        t = t.copy(status = status, completedAt = if (status == TaskStatus.done) Instant.now() else null)
        if (status == TaskStatus.done) t = t.copy(checklist = t.checklist.map { it.copy(isDone = true) })
        save(t, when (status) {
            TaskStatus.done -> L("tasks.toast.completed")
            TaskStatus.inProgress -> L("tasks.toast.started")
            else -> L("tasks.toast.reopened")
        })
    }

    suspend fun toggleChecklist(id: String, item: String) {
        var t = task(id) ?: return
        if (t.checklist.none { it.id == item }) return
        t = t.copy(checklist = t.checklist.map { if (it.id == item) it.copy(isDone = !it.isDone) else it })
        if (t.status == TaskStatus.todo) t = t.copy(status = TaskStatus.inProgress)
        save(t, null)
    }

    private suspend fun save(task: EmployeeTask, message: String?) {
        val previous = task(task.id) ?: return
        tasks = tasks.map { if (it.id == task.id) task else it } // optimistic update
        try {
            repository.update(task)
            message?.let { toasts.success(it) }
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            tasks = tasks.map { if (it.id == task.id) previous else it }
            toasts.error(e)
        }
    }
}

class AnnouncementsStore(private val repository: AnnouncementRepository, private val toasts: ToastCenter) {
    var items by mutableStateOf<List<Announcement>>(emptyList())
        private set
    var state by mutableStateOf<LoadState>(LoadState.Idle)
    var updatingRSVP by mutableStateOf(false)
        private set

    fun clear() { items = emptyList(); state = LoadState.Idle }

    suspend fun setAttending(id: String, attending: Boolean) {
        updatingRSVP = true
        try {
            val a = repository.setAttending(id, attending)
            items = items.map { if (it.id == id) a else it }
            if (attending) toasts.success(L("announcements.rsvp.done")) else toasts.info(L("announcements.rsvp.cancelled"))
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            toasts.error(e)
        } finally {
            updatingRSVP = false
        }
    }

    suspend fun load(force: Boolean = false) {
        if (state == LoadState.Loaded && !force) return
        if (items.isEmpty()) state = LoadState.Loading
        try {
            items = repository.fetchAnnouncements()
            state = LoadState.Loaded
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            if (items.isEmpty()) state = LoadState.Failed(e.userMessage)
        }
    }

    fun item(id: String): Announcement? = items.firstOrNull { it.id == id }
    val unreadCount: Int get() = items.count { !it.isRead }

    val upcomingEvents: List<Announcement>
        get() = items.filter { (it.eventDate ?: Instant.MIN) > Instant.now() }.sortedBy { it.eventDate }

    suspend fun markRead(id: String) {
        val a = item(id) ?: return
        if (a.isRead) return
        items = items.map { if (it.id == id) it.copy(isRead = true) else it }
        repository.markRead(id)
    }
}
