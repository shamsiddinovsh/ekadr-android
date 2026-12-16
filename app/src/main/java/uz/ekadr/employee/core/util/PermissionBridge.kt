package uz.ekadr.employee.core.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.CompletableDeferred

/**
 * Runtime permission requests from non-UI code (location, camera), like the iOS system prompts that
 * `CLLocationManager` / `AVCaptureDevice` show by themselves. Registered by the activity at creation.
 */
object PermissionBridge {
    private var launcher: ActivityResultLauncher<Array<String>>? = null
    private var pending: CompletableDeferred<Map<String, Boolean>>? = null

    fun register(activity: ComponentActivity) {
        launcher = activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            pending?.complete(result)
            pending = null
        }
    }

    suspend fun request(permissions: Array<String>): Map<String, Boolean> {
        val l = launcher ?: return emptyMap()
        pending?.complete(emptyMap())
        val d = CompletableDeferred<Map<String, Boolean>>()
        pending = d
        ctx?.let { c -> permissions.forEach { markAsked(c, it) } }
        l.launch(permissions)
        return d.await()
    }

    private var ctx: Context? = null
    fun attach(context: Context) { ctx = context.applicationContext }

    private fun prefs(c: Context) = c.getSharedPreferences("ek.permissions", Context.MODE_PRIVATE)
    fun wasAsked(c: Context, permission: String) = prefs(c).getBoolean(permission, false)
    private fun markAsked(c: Context, permission: String) = prefs(c).edit().putBoolean(permission, true).apply()

    /** Opens this app's page in system Settings (the iOS `openSettingsURLString`). */
    fun openAppSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
