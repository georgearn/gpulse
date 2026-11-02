package app.pulse.core.data.store

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import app.pulse.core.garmin.ApiKeySource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/** Holds the Personal API key encrypted with a key that never leaves the Android Keystore. */
@Singleton
class GarminKeyStore @Inject constructor(@ApplicationContext context: Context) : ApiKeySource {
    private val prefs = context.getSharedPreferences("garmin_key", Context.MODE_PRIVATE)

    fun hasKey(): Boolean = prefs.contains(ENTRY)

    fun save(key: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, secretKey()) }
        val sealed = cipher.doFinal(key.trim().toByteArray(Charsets.UTF_8))
        prefs.edit().putString(ENTRY, encode(cipher.iv) + SEPARATOR + encode(sealed)).apply()
    }

    fun clear() {
        prefs.edit().remove(ENTRY).apply()
    }

    override fun apiKey(): String? {
        val stored = prefs.getString(ENTRY, null) ?: return null
        val (iv, sealed) = stored.split(SEPARATOR).takeIf { it.size == 2 } ?: return null
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, decode(iv)))
            String(cipher.doFinal(decode(sealed)), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
        return generator.generateKey()
    }

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)

    private fun decode(text: String) = Base64.decode(text, Base64.NO_WRAP)

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "garmin_personal_api_key"
        const val ENTRY = "sealed_key"
        const val SEPARATOR = ":"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val TAG_BITS = 128
    }
}
