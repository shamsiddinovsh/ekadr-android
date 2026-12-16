package uz.ekadr.employee

import android.app.Application
import uz.ekadr.employee.core.config.AppConfig
import uz.ekadr.employee.core.l10n.Localizer
import uz.ekadr.employee.core.util.Haptics
import uz.ekadr.employee.core.util.PermissionBridge

class EKadrApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        Localizer.init(this)
        PermissionBridge.attach(this)
        Haptics.init(this)
        AppConfig.shared = AppConfig.load()
    }

    companion object {
        lateinit var instance: EKadrApplication
            private set
    }
}
