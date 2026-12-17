package me.bmax.apatch.util

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Persists the user's SuperKey encrypted with an Android Keystore AES key. */
object SuperKeyStore {
    private const val TAG = "SuperKeyStore"
    private const val ALIAS = "kpm_superkey"
    private const val PREF_KEY = "superkey_enc"
    private const val PROVIDER = "AndroidKeyStore"
    private const val TRANSFORM = "AES/GCM/NoPadding"

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    fun save(prefs: SharedPreferences, key: String) {
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, secretKey()) }
            val data = cipher.iv + cipher.doFinal(key.toByteArray())
            prefs.edit().putString(PREF_KEY, Base64.encodeToString(data, Base64.NO_WRAP)).apply()
        }.onFailure { Log.e(TAG, "save failed", it) }
    }

    fun load(prefs: SharedPreferences): String? = runCatching {
        val raw = prefs.getString(PREF_KEY, null) ?: return null
        val data = Base64.decode(raw, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORM).apply {
            init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, data, 0, 12))
        }
        String(cipher.doFinal(data, 12, data.size - 12))
    }.onFailure { Log.e(TAG, "load failed", it) }.getOrNull()

    fun clear(prefs: SharedPreferences) {
        prefs.edit().remove(PREF_KEY).apply()
    }
}
