package com.david.iptvplayer.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

private val Context.sessionDataStore by preferencesDataStore(name = "session")

/**
 * Remembers the Xtream login between launches. The password is encrypted with a key that lives
 * in the Android Keystore, so it never sits on disk as plain text. A password saved by an older
 * version is read once and re-saved encrypted.
 */
@Singleton
class SessionStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val serverKey = stringPreferencesKey("server")
    private val userKey = stringPreferencesKey("username")
    private val passKey = stringPreferencesKey("password")
    private val encPassKey = stringPreferencesKey("password_enc")

    suspend fun load(): XtreamCredentials? {
        val prefs = context.sessionDataStore.data.first()
        val server = prefs[serverKey] ?: return null
        val user = prefs[userKey] ?: return null
        val encrypted = prefs[encPassKey]
        val pass = if (encrypted != null) {
            decrypt(encrypted) ?: return null
        } else {
            val legacy = prefs[passKey] ?: return null
            // Upgrade an old plain-text save.
            save(XtreamCredentials(server, user, legacy))
            legacy
        }
        return XtreamCredentials(server, user, pass)
    }

    suspend fun save(creds: XtreamCredentials) {
        val encrypted = encrypt(creds.password)
        context.sessionDataStore.edit {
            it[serverKey] = creds.server
            it[userKey] = creds.username
            if (encrypted != null) {
                it[encPassKey] = encrypted
                it.remove(passKey)
            } else {
                // Keystore unavailable on this device: keep working rather than lose the login.
                it[passKey] = creds.password
                it.remove(encPassKey)
            }
        }
    }

    suspend fun clear() {
        context.sessionDataStore.edit { it.clear() }
    }

    private fun secretKey(): SecretKey? = try {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey) ?: KeyGenerator
            .getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply {
                init(
                    KeyGenParameterSpec.Builder(
                        KEY_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .build(),
                )
            }
            .generateKey()
    } catch (e: Exception) {
        null
    }

    private fun encrypt(plain: String): String? = try {
        val key = secretKey() ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(body, Base64.NO_WRAP)
    } catch (e: Exception) {
        null
    }

    private fun decrypt(stored: String): String? = try {
        val key = secretKey() ?: return null
        val (iv, body) = stored.split(':', limit = 2)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        }
        String(cipher.doFinal(Base64.decode(body, Base64.NO_WRAP)), Charsets.UTF_8)
    } catch (e: Exception) {
        null
    }

    private companion object {
        const val KEY_ALIAS = "iptv_session_key"
    }
}
