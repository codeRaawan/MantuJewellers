package com.mantujewellers.billing.security

data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String,
    val role: String
)

interface CredentialStore {
    fun saveSession(session: AuthSession)
    fun getSession(): AuthSession?
    fun clearSession()
    fun saveSupabaseConfig(url: String, anonKey: String)
    fun getSupabaseUrl(): String
    fun getSupabaseAnonKey(): String
    fun isSupabaseConfigured(): Boolean
    fun getHardwareId(): String
}
