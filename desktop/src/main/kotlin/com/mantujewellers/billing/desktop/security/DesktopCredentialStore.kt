package com.mantujewellers.billing.desktop.security

import com.mantujewellers.billing.security.AuthSession
import com.mantujewellers.billing.security.CredentialStore
import java.io.File
import java.net.InetAddress
import java.security.SecureRandom
import java.util.Base64
import java.util.Properties
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class DesktopCredentialStore(private val dataDir: File) : CredentialStore {

    private val propsFile = File(dataDir, "credentials.properties")
    private val keyFile = File(dataDir, ".mj_key")
    private val props = Properties()
    private val defaults = Properties()

    init {
        dataDir.mkdirs()
        if (propsFile.exists()) {
            runCatching { propsFile.inputStream().use { props.load(it) } }
        }
        javaClass.classLoader.getResourceAsStream("supabase.properties")?.use {
            runCatching { defaults.load(it) }
        }
    }

    private fun saveProps() {
        propsFile.parentFile?.mkdirs()
        propsFile.outputStream().use { props.store(it, "MantuJewellers Desktop Credentials") }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        if (keyFile.exists()) {
            val encoded = keyFile.readBytes()
            if (encoded.size == 32) {
                return SecretKeySpec(encoded, "AES")
            }
        }
        val key = KeyGenerator.getInstance("AES").apply { init(256, SecureRandom()) }.generateKey()
        keyFile.writeBytes(key.encoded)
        return key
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
        return Base64.getEncoder().encodeToString(combined)
    }

    private fun decrypt(encoded: String): String? {
        return try {
            val combined = Base64.getDecoder().decode(encoded)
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
        props["enc_access"] = encrypt(session.accessToken)
        props["enc_refresh"] = encrypt(session.refreshToken)
        props["user_id"] = session.userId
        props["user_email"] = session.email
        props["user_role"] = session.role
        saveProps()
    }

    override fun getSession(): AuthSession? {
        val encAccess = props.getProperty("enc_access") ?: return null
        val encRefresh = props.getProperty("enc_refresh") ?: return null
        val access = decrypt(encAccess) ?: return null
        val refresh = decrypt(encRefresh) ?: return null
        val userId = props.getProperty("user_id") ?: return null
        val email = props.getProperty("user_email", "")
        val role = props.getProperty("user_role", "STAFF")
        return AuthSession(access, refresh, userId, email, role)
    }

    override fun clearSession() {
        props.remove("enc_access")
        props.remove("enc_refresh")
        props.remove("user_id")
        props.remove("user_email")
        props.remove("user_role")
        saveProps()
    }

    override fun saveSupabaseConfig(url: String, anonKey: String) {
        props["sb_url"] = url.trim().trimEnd('/')
        props["sb_anon"] = anonKey.trim()
        saveProps()
    }

    override fun getSupabaseUrl(): String {
        val saved = props.getProperty("sb_url")
        if (!saved.isNullOrBlank()) return saved
        return defaults.getProperty("SUPABASE_URL", "").trim().trimEnd('/')
    }

    override fun getSupabaseAnonKey(): String {
        val saved = props.getProperty("sb_anon")
        if (!saved.isNullOrBlank()) return saved
        return defaults.getProperty("SUPABASE_ANON_KEY", "").trim()
    }

    override fun isSupabaseConfigured(): Boolean =
        getSupabaseUrl().isNotBlank() && getSupabaseAnonKey().isNotBlank()

    override fun getHardwareId(): String {
        val existing = props.getProperty("hardware_id")
        if (!existing.isNullOrBlank()) return existing
        val host = runCatching { InetAddress.getLocalHost().hostName }.getOrDefault("PC")
        val generated = "WIN-$host-${UUID.randomUUID().toString().take(12).uppercase()}"
        props["hardware_id"] = generated
        saveProps()
        return generated
    }
}
