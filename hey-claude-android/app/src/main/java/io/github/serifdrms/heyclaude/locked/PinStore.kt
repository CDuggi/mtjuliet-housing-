package io.github.serifdrms.heyclaude.locked

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.core.content.edit
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Keeps the screen lock PIN for voice unlock, encrypted with a key that never leaves the
 * phone's Keystore. The app has to be able to read it while the phone is locked, so this
 * protects against copying the file, not against someone who controls the phone.
 */
class PinStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("lock", Context.MODE_PRIVATE)

    fun exists(): Boolean = prefs.contains(KEY)

    fun save(pin: String) {
        require(isValid(pin))
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.iv + cipher.doFinal(pin.toByteArray())
        prefs.edit { putString(KEY, Base64.encodeToString(sealed, Base64.NO_WRAP)) }
    }

    fun load(): String? {
        val sealed = prefs.getString(KEY, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, IV_BYTES))
            String(cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES))
        } catch (e: GeneralSecurityException) {
            Log.w("PinStore", "Stored PIN can't be read")
            null
        }
    }

    fun delete() {
        prefs.edit { remove(KEY) }
        runCatching { keyStore().deleteEntry(ALIAS) }
    }

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun key(): SecretKey =
        keyStore().getKey(ALIAS, null) as? SecretKey
            ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
                init(
                    KeyGenParameterSpec.Builder(
                        ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build(),
                )
                generateKey()
            }

    companion object {
        private const val KEY = "pin"
        private const val ALIAS = "voice_unlock_pin"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12

        /** Plain letters and digits only; a pattern can't be typed. */
        fun isValid(pin: String): Boolean = Regex("[A-Za-z0-9]{4,16}").matches(pin)
    }
}
