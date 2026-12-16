package uz.ekadr.employee.core.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.network.userMessage
import uz.ekadr.employee.core.util.Haptics
import java.util.UUID

data class ToastMessage(
    val style: Style,
    val title: String,
    val message: String? = null,
    val id: String = UUID.randomUUID().toString(),
) {
    enum class Style { success, error, info, warning }
}

/** App-wide toast presenter. Any store or view can show feedback through it. */
class ToastCenter(private val scope: CoroutineScope) {
    var current by mutableStateOf<ToastMessage?>(null)
        private set
    private var dismissJob: Job? = null

    fun show(style: ToastMessage.Style, title: String, message: String? = null) {
        current = ToastMessage(style, title, message)
        when (style) {
            ToastMessage.Style.success -> Haptics.success()
            ToastMessage.Style.error -> Haptics.error()
            ToastMessage.Style.warning -> Haptics.warning()
            ToastMessage.Style.info -> Haptics.tap()
        }
        dismissJob?.cancel()
        dismissJob = scope.launch {
            delay(3_000)
            dismiss()
        }
    }

    fun success(title: String, message: String? = null) = show(ToastMessage.Style.success, title, message)
    fun error(title: String, message: String? = null) = show(ToastMessage.Style.error, title, message)
    fun error(error: Throwable) = show(ToastMessage.Style.error, L("common.errorTitle"), error.userMessage)
    fun info(title: String, message: String? = null) = show(ToastMessage.Style.info, title, message)

    fun dismiss() { current = null }
}
