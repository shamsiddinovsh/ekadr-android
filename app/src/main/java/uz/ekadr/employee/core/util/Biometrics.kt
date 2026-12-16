package uz.ekadr.employee.core.util

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.suspendCancellableCoroutine
import uz.ekadr.employee.core.l10n.L
import java.lang.ref.WeakReference
import javax.crypto.Cipher
import kotlin.coroutines.resume

/**
 * Thin wrapper over AndroidX Biometric (the iOS `LocalAuthentication` wrapper). Checks are real
 * (device fingerprint / face unlock, class 3 "strong" biometrics only).
 */
object Biometrics {
    private var activityRef: WeakReference<FragmentActivity>? = null
    private var appContext: Context? = null

    fun attach(activity: FragmentActivity) {
        activityRef = WeakReference(activity)
        appContext = activity.applicationContext
    }

    val isAvailable: Boolean
        get() {
            val ctx = appContext ?: return false
            return BiometricManager.from(ctx).canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
        }

    /** Generic name — Android does not tell which biometry (fingerprint / face) the user enrolled. */
    val name: String get() = L("biometric.android.name")
    /** Symbol for the biometric method (fingerprint on Android). */
    val icon: String get() = "touchid"

    suspend fun authenticate(reason: String): Boolean = prompt(reason, null) != null

    /** Shows the prompt bound to `cipher`; returns the unlocked cipher, or null when cancelled / failed. */
    suspend fun unlock(cipher: Cipher, reason: String): Cipher? = prompt(reason, cipher)?.cipher

    private suspend fun prompt(reason: String, cipher: Cipher?): BiometricPrompt.CryptoObject? {
        val activity = activityRef?.get() ?: return null
        return suspendCancellableCoroutine { cont ->
            val callback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (cont.isActive) cont.resume(result.cryptoObject ?: BiometricPrompt.CryptoObject(Cipher.getInstance("AES/GCM/NoPadding")))
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (cont.isActive) cont.resume(null)
                }
            }
            val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback)
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle("eKadr")
                .setSubtitle(reason)
                .setNegativeButtonText(L("common.cancel"))
                .setAllowedAuthenticators(BIOMETRIC_STRONG)
                .build()
            if (cipher != null) prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher)) else prompt.authenticate(info)
            cont.invokeOnCancellation { prompt.cancelAuthentication() }
        }
    }
}
