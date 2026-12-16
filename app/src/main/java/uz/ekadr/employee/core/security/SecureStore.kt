package uz.ekadr.employee.core.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.spec.MGF1ParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec

/**
 * Android Keystore counterpart of the iOS `KeychainStore`. Items are bound to this device: the keys live
 * in the hardware-backed Keystore and cannot be exported or restored to another phone from a backup.
 *
 * * [set] / [data] — AES-GCM with a Keystore key (readable after the device was unlocked).
 * * [setBiometryProtected] — readable only after a biometric prompt of the currently enrolled biometry
 *   (enrolling a new fingerprint / face invalidates it). Writing needs no prompt: the data is sealed with
 *   a random AES key that is wrapped by the public half of a Keystore RSA key; only the private half,
 *   unlocked by [BiometricPrompt], can unwrap it.
 */
class SecureStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("ek.secure", Context.MODE_PRIVATE)
    private val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private companion object {
        const val AES_ALIAS = "uz.ekadr.employee.session"
        const val BIO_ALIAS = "uz.ekadr.employee.session.biometric"
        val OAEP = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT)
    }

    private fun aesKey(): SecretKey {
        (keyStore.getKey(AES_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(AES_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    fun set(data: ByteArray, account: String): Boolean = runCatching {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, aesKey())
        val sealed = c.iv + c.doFinal(data)
        prefs.edit().putString(account, Base64.encodeToString(sealed, Base64.NO_WRAP)).apply()
    }.isSuccess

    fun data(account: String): ByteArray? = runCatching {
        val sealed = Base64.decode(prefs.getString(account, null) ?: return null, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, aesKey(), GCMParameterSpec(128, sealed, 0, 12))
        c.doFinal(sealed, 12, sealed.size - 12)
    }.getOrNull()

    fun delete(account: String) {
        prefs.edit().remove(account).apply()
        if (account.endsWith("-biometric")) runCatching { keyStore.deleteEntry(BIO_ALIAS) }
    }

    // MARK: Biometry-protected

    private fun biometricPublicKey(): java.security.PublicKey {
        if (!keyStore.containsAlias(BIO_ALIAS)) {
            val gen = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore")
            gen.initialize(
                KeyGenParameterSpec.Builder(BIO_ALIAS, KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(2048)
                    .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA1)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
                    .setUserAuthenticationRequired(true)
                    .setInvalidatedByBiometricEnrollment(true)
                    .build()
            )
            gen.generateKeyPair()
        }
        // Encrypting with a plain copy of the public key needs no user authentication.
        val pub = keyStore.getCertificate(BIO_ALIAS).publicKey
        return KeyFactory.getInstance(pub.algorithm).generatePublic(X509EncodedKeySpec(pub.encoded))
    }

    fun setBiometryProtected(data: ByteArray, account: String): Boolean = runCatching {
        val dataKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val aes = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, dataKey) }
        val sealed = aes.iv + aes.doFinal(data)
        val rsa = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding").apply { init(Cipher.ENCRYPT_MODE, biometricPublicKey(), OAEP) }
        val wrapped = rsa.doFinal(dataKey.encoded)
        prefs.edit()
            .putString("$account.key", Base64.encodeToString(wrapped, Base64.NO_WRAP))
            .putString(account, Base64.encodeToString(sealed, Base64.NO_WRAP))
            .apply()
    }.isSuccess

    /**
     * Cipher to hand to the biometric prompt (`BiometricPrompt.CryptoObject`). Null when there is no
     * protected item or the key was invalidated by a new biometric enrollment.
     */
    fun biometricCipher(): Cipher? = try {
        val key = keyStore.getKey(BIO_ALIAS, null) as? PrivateKey ?: return null
        Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding").apply { init(Cipher.DECRYPT_MODE, key, OAEP) }
    } catch (e: KeyPermanentlyInvalidatedException) {
        runCatching { keyStore.deleteEntry(BIO_ALIAS) }
        null
    } catch (e: Exception) {
        null
    }

    /** Reads the biometry-protected item with the cipher the prompt unlocked. */
    fun biometryProtectedData(account: String, unlocked: Cipher): ByteArray? = runCatching {
        val wrapped = Base64.decode(prefs.getString("$account.key", null) ?: return null, Base64.NO_WRAP)
        val sealed = Base64.decode(prefs.getString(account, null) ?: return null, Base64.NO_WRAP)
        val dataKey = SecretKeySpec(unlocked.doFinal(wrapped), "AES")
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, dataKey, GCMParameterSpec(128, sealed, 0, 12))
        c.doFinal(sealed, 12, sealed.size - 12)
    }.getOrNull()

    fun deleteBiometryProtected(account: String) {
        prefs.edit().remove(account).remove("$account.key").apply()
        runCatching { keyStore.deleteEntry(BIO_ALIAS) }
    }
}
