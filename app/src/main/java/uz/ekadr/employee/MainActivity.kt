package uz.ekadr.employee

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import uz.ekadr.employee.app.AppContainer
import uz.ekadr.employee.app.LocalContainer
import uz.ekadr.employee.app.RootView
import uz.ekadr.employee.core.config.AppConfig
import uz.ekadr.employee.core.util.Biometrics
import uz.ekadr.employee.core.util.PermissionBridge

class MainActivity : FragmentActivity() {
    private lateinit var container: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_EKadr)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PermissionBridge.register(this)
        Biometrics.attach(this)

        container = holder ?: AppContainer(applicationContext, AppConfig.shared, launchFlags(intent)).also { holder = it }

        // Revealed salary amounts are hidden again in the background, so the biometric check is asked on return.
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) { container.payroll.isRevealed = false }
        })

        if (savedInstanceState == null) intent?.data?.let { container.handle(it) }

        setContent {
            CompositionLocalProvider(LocalContainer provides container) {
                RootView { dark ->
                    val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.data?.let { container.handle(it) }
    }

    /** Debug-only launch flags (iOS launch arguments for UI tests), e.g. `adb shell am start --esa ekFlags EKUITest,EKLoggedIn`. */
    private fun launchFlags(intent: Intent?): Set<String> {
        if (!BuildConfig.DEBUG || intent == null) return emptySet()
        val arr = intent.getStringArrayExtra("ekFlags")?.toList() ?: intent.getStringExtra("ekFlags")?.split(",") ?: emptyList()
        return arr.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    companion object {
        /** Survives configuration changes (the activity is portrait-only, but dark-mode / locale changes recreate it). */
        private var holder: AppContainer? = null
    }
}
