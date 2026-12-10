package com.mantujewellers.billing.security

import android.content.Context
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.mantujewellers.billing.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SecureCredentialStore @Inject constructor(
    @ApplicationContext private val context: Context
) : CredentialStore {
    private val prefs = context.getSharedPreferences("mj_secure_prefs", Context.MODE_PRIVATE)
    private val keyAlias = "mj_keystore_aes_key"

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()

        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply { init(spec) }
            .generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + cipherText.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(cipherText, 0, combined, 1 + iv.size, cipherText.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String? {
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            val ivLen = combined[0].toInt() and 0xFF
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val cipherText = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        } catch (_: Throwable) {
            null
        }
    }

    override fun saveSession(session: AuthSession) {
        prefs.edit()
            .putString("enc_access", encrypt(session.accessToken))
            .putString("enc_refresh", encrypt(session.refreshToken))
            .putString("user_id", session.userId)
            .putString("user_email", session.email)
            .putString("user_role", session.role)
            .apply()
    }

    override fun getSession(): AuthSession? {
        val encAccess = prefs.getString("enc_access", null) ?: return null
        val encRefresh = prefs.getString("enc_refresh", null) ?: return null
        val access = decrypt(encAccess) ?: return null
        val refresh = decrypt(encRefresh) ?: return null
        val userId = prefs.getString("user_id", null) ?: return null
        val email = prefs.getString("user_email", "") ?: ""
        val role = prefs.getString("user_role", "STAFF") ?: "STAFF"
        return AuthSession(access, refresh, userId, email, role)
    }

    override fun clearSession() {
        prefs.edit()
            .remove("enc_access")
            .remove("enc_refresh")
            .remove("user_id")
            .remove("user_email")
            .remove("user_role")
            .apply()
    }

    override fun getHardwareId(): String {
        val existing = prefs.getString("hardware_id", null)
        if (!existing.isNullOrBlank()) return existing
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        val generated = if (!androidId.isNullOrBlank()) "AND-$androidId" else "UUID-${UUID.randomUUID()}"
        prefs.edit().putString("hardware_id", generated).apply()
        return generated
    }

    override fun saveSupabaseConfig(url: String, anonKey: String) {
        prefs.edit()
            .putString("sb_url", url.trim().trimEnd('/'))
            .putString("sb_anon", anonKey.trim())
            .apply()
    }

    override fun getSupabaseUrl(): String {
        val saved = prefs.getString("sb_url", null)
        return if (!saved.isNullOrBlank()) saved else BuildConfig.SUPABASE_URL.trim().trimEnd('/')
    }

    override fun getSupabaseAnonKey(): String {
        val saved = prefs.getString("sb_anon", null)
        return if (!saved.isNullOrBlank()) saved else BuildConfig.SUPABASE_ANON_KEY.trim()
    }

    override fun isSupabaseConfigured(): Boolean {
        return getSupabaseUrl().isNotBlank() && getSupabaseAnonKey().isNotBlank()
    }
}
