package uz.ekadr.employee.core.security

import android.content.SharedPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import uz.ekadr.employee.core.util.EKDate
import uz.ekadr.employee.core.util.secondsFromNow
import java.time.Instant
import javax.crypto.Cipher

/**
 * Access / refresh tokens of the signed-in employee.
 *
 * * Kept in memory for the running app; written to the Keystore-encrypted store only when "Remember me" is on.
 * * Never written to plain preferences, files or logs. Passwords are never stored at all.
 */
class TokenStore(private val secure: SecureStore, private val defaults: SharedPreferences) {
    @Serializable
    data class Tokens(val accessToken: String, val refreshToken: String? = null, val expiresAt: EKDate)

    private companion object {
        const val ACCOUNT = "tokens"
        const val BIOMETRIC_ACCOUNT = "tokens-biometric"
        val json = Json { ignoreUnknownKeys = true }
    }

    var tokens: Tokens? = null
        private set
    private var persists = false

    /** Keep a biometric-protected copy of the refresh token for "Sign in with biometrics". */
    var biometricBackup: Boolean = false
        set(value) {
            field = value
            if (!value) secure.deleteBiometryProtected(BIOMETRIC_ACCOUNT) else writeBiometricCopy()
        }

    /** Set when a biometric-protected session exists (the item itself cannot be probed without a prompt). */
    var hasBiometricSession: Boolean
        get() = defaults.getBoolean("hasBiometricSession", false)
        set(value) = defaults.edit().putBoolean("hasBiometricSession", value).apply()

    val accessToken: String? get() = tokens?.accessToken
    val refreshToken: String? get() = tokens?.refreshToken
    val hasSession: Boolean get() = tokens != null

    private fun encode(t: Tokens) = json.encodeToString(Tokens.serializer(), t).toByteArray()
    private fun decode(b: ByteArray) = runCatching { json.decodeFromString(Tokens.serializer(), String(b)) }.getOrNull()

    /** Saves tokens from a login or refresh response. `persist` — "Remember me". */
    fun save(accessToken: String, refreshToken: String?, expiresIn: Int, persist: Boolean? = null) {
        persist?.let { persists = it }
        val t = Tokens(accessToken, refreshToken ?: tokens?.refreshToken, Instant.now().plusSeconds(maxOf(expiresIn, 0).toLong()))
        tokens = t
        if (persists) secure.set(encode(t), ACCOUNT) else secure.delete(ACCOUNT)
        if (biometricBackup) writeBiometricCopy()
    }

    private fun writeBiometricCopy() {
        val t = tokens ?: return
        hasBiometricSession = secure.setBiometryProtected(encode(t), BIOMETRIC_ACCOUNT)
    }

    /** Cipher for the biometric prompt; null when there is nothing to unlock (or biometry changed). */
    fun biometricCipher(): Cipher? = if (hasBiometricSession) secure.biometricCipher() else null

    /** Restores the biometric-protected session with the cipher the prompt unlocked. */
    fun restoreWithBiometrics(unlocked: Cipher): Boolean {
        val data = secure.biometryProtectedData(BIOMETRIC_ACCOUNT, unlocked) ?: return false
        tokens = decode(data) ?: return false
        return true
    }

    /** Restores a remembered session at launch. Returns false when there is nothing to restore. */
    fun restore(): Boolean {
        val t = secure.data(ACCOUNT)?.let { decode(it) } ?: return false
        tokens = t
        persists = true
        return true
    }

    /** "Remember me" changed while signed in: write or delete the remembered copy. */
    fun setPersist(persist: Boolean) {
        persists = persist
        val t = tokens
        if (persist && t != null) secure.set(encode(t), ACCOUNT) else secure.delete(ACCOUNT)
    }

    /** Access token expires within the next minute — refresh before using it. */
    val isAccessTokenExpiring: Boolean
        get() {
            val t = tokens ?: return true
            return t.expiresAt.secondsFromNow < 60
        }

    /** Ends the session on this device: memory, remembered and biometric copies. */
    fun clear() {
        tokens = null
        persists = false
        secure.delete(ACCOUNT)
        secure.deleteBiometryProtected(BIOMETRIC_ACCOUNT)
        hasBiometricSession = false
    }
}
