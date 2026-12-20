package com.david.iptvplayer.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.david.iptvplayer.data.model.XtreamCredentials
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

private val Context.sessionDataStore by preferencesDataStore(name = "iptv_session")
@Singleton
class SessionStore @Inject constructor(@ApplicationContext private val context:Context) {
    private val server=stringPreferencesKey("server")
    private val username=stringPreferencesKey("username")
    private val password=stringPreferencesKey("password")
    private val encrypted=stringPreferencesKey("password_encrypted")
    @Synchronized private fun secret():SecretKey {
        val ks=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey("iptv_session_aes",null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("iptv_session_aes",KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    private fun encrypt(raw:String):String {
        val c=Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE,secret())
        return Base64.encodeToString(c.iv,Base64.NO_WRAP)+":"+Base64.encodeToString(c.doFinal(raw.toByteArray()),Base64.NO_WRAP)
    }
    private fun decrypt(raw:String):String {
        val parts=raw.split(":"); val c=Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE,secret(),GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)))
        return String(c.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),Charsets.UTF_8)
    }
    val credentials=context.sessionDataStore.data.map { p ->
        val s=p[server]; val u=p[username]; val pw=p[encrypted]?.let { runCatching { decrypt(it) }.getOrNull() } ?: p[password]
        if(s.isNullOrBlank() || u.isNullOrBlank() || pw.isNullOrBlank()) null else XtreamCredentials(s,u,pw)
    }
    suspend fun save(c:XtreamCredentials) {
        val enc=encrypt(c.password)
        context.sessionDataStore.edit { p -> p[server]=c.server;p[username]=c.username;p[encrypted]=enc;p.remove(password) }
    }
    suspend fun clear() { context.sessionDataStore.edit { it.clear() } }
}
