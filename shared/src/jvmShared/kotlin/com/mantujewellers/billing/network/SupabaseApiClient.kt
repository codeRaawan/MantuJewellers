package com.mantujewellers.billing.network

import com.mantujewellers.billing.security.AuthSession
import com.mantujewellers.billing.security.CredentialStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.BufferedReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Error(val message: String, val code: Int = -1) : ApiResult<Nothing>()
}

class SupabaseApiClient(
    private val credentialStore: CredentialStore
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun signInWithPassword(email: String, password: String): ApiResult<AuthSession> =
        withContext(Dispatchers.IO) {
            val baseUrl = credentialStore.getSupabaseUrl()
            val anonKey = credentialStore.getSupabaseAnonKey()
            if (baseUrl.isBlank() || anonKey.isBlank()) {
                return@withContext ApiResult.Error("Supabase URL/Key configure nahi hai")
            }

            val body = """{"email":${quote(email.trim())},"password":${quote(password)}}"""
            val resp = request(
                method = "POST",
                url = "$baseUrl/auth/v1/token?grant_type=password",
                anonKey = anonKey,
                bearerToken = null,
                body = body
            )
            when (resp) {
                is ApiResult.Error -> ApiResult.Error("Login galat hai, dobara check karo.", resp.code)
                is ApiResult.Success -> {
                    try {
                        val obj = json.parseToJsonElement(resp.data).jsonObject
                        val access = obj["access_token"]?.jsonPrimitive?.content
                            ?: return@withContext ApiResult.Error("Login galat hai, dobara check karo.")
                        val refresh = obj["refresh_token"]?.jsonPrimitive?.content ?: ""
                        val user = obj["user"]?.jsonObject
                        val userId = user?.get("id")?.jsonPrimitive?.content ?: ""
                        val userEmail = user?.get("email")?.jsonPrimitive?.content ?: email.trim()
                        val role = fetchUserRole(baseUrl, anonKey, access, userId) ?: "STAFF"
                        val session = AuthSession(access, refresh, userId, userEmail, role)
                        credentialStore.saveSession(session)
                        ApiResult.Success(session)
                    } catch (_: Throwable) {
                        ApiResult.Error("Login galat hai, dobara check karo.")
                    }
                }
            }
        }

    private fun fetchUserRole(baseUrl: String, anonKey: String, accessToken: String, userId: String): String? {
        val resp = request(
            method = "GET",
            url = "$baseUrl/rest/v1/profiles?id=eq.$userId&select=role",
            anonKey = anonKey,
            bearerToken = accessToken,
            body = null
        )
        return if (resp is ApiResult.Success) {
            val arr = json.parseToJsonElement(resp.data) as? JsonArray
            arr?.firstOrNull()?.jsonObject?.get("role")?.jsonPrimitive?.content
        } else null
    }

    suspend fun activateDevice(
        activationKey: String,
        deviceCode: String,
        hardwareId: String,
        deviceName: String
    ): ApiResult<String> = withContext(Dispatchers.IO) {
        val baseUrl = credentialStore.getSupabaseUrl()
        val anonKey = credentialStore.getSupabaseAnonKey()
        val session = credentialStore.getSession()
            ?: return@withContext ApiResult.Error("Session nahi mila, pehle login karo")

        val body = """{"activationKey":${quote(activationKey)},"deviceCode":${quote(deviceCode)},"hardwareId":${quote(hardwareId)},"deviceName":${quote(deviceName)}}"""
        val resp = request(
            method = "POST",
            url = "$baseUrl/functions/v1/activate-device",
            anonKey = anonKey,
            bearerToken = session.accessToken,
            body = body
        )
        when (resp) {
            is ApiResult.Error -> ApiResult.Error(parseEdgeError(resp.message), resp.code)
            is ApiResult.Success -> ApiResult.Success(resp.data)
        }
    }

    suspend fun verifyLicense(hardwareId: String): ApiResult<Boolean> = withContext(Dispatchers.IO) {
        val baseUrl = credentialStore.getSupabaseUrl()
        val anonKey = credentialStore.getSupabaseAnonKey()
        val session = credentialStore.getSession() ?: return@withContext ApiResult.Error("No session")
        val body = """{"hardwareId":${quote(hardwareId)}}"""
        val resp = request(
            method = "POST",
            url = "$baseUrl/functions/v1/verify-license",
            anonKey = anonKey,
            bearerToken = session.accessToken,
            body = body
        )
        when (resp) {
            is ApiResult.Error -> ApiResult.Error(parseEdgeError(resp.message), resp.code)
            is ApiResult.Success -> {
                val obj = json.parseToJsonElement(resp.data).jsonObject
                val valid = obj["valid"]?.jsonPrimitive?.booleanOrNull ?: false
                ApiResult.Success(valid)
            }
        }
    }

    suspend fun revokeDevice(deviceId: String, reason: String): ApiResult<Unit> = withContext(Dispatchers.IO) {
        val baseUrl = credentialStore.getSupabaseUrl()
        val anonKey = credentialStore.getSupabaseAnonKey()
        val session = credentialStore.getSession() ?: return@withContext ApiResult.Error("No session")
        val body = """{"deviceId":${quote(deviceId)},"reason":${quote(reason)}}"""
        when (val resp = request("POST", "$baseUrl/functions/v1/revoke-device", anonKey, session.accessToken, body)) {
            is ApiResult.Error -> ApiResult.Error(parseEdgeError(resp.message), resp.code)
            is ApiResult.Success -> ApiResult.Success(Unit)
        }
    }

    suspend fun deleteWhere(table: String, column: String, value: String): ApiResult<String> = withContext(Dispatchers.IO) {
        val baseUrl = credentialStore.getSupabaseUrl()
        val anonKey = credentialStore.getSupabaseAnonKey()
        val session = credentialStore.getSession() ?: return@withContext ApiResult.Error("No session")
        val first = request(
            method = "DELETE",
            url = "$baseUrl/rest/v1/$table?$column=eq.$value",
            anonKey = anonKey,
            bearerToken = session.accessToken,
            body = null
        )
        if (first is ApiResult.Error && first.code == 401 && refreshSession()) {
            val refreshed = credentialStore.getSession() ?: return@withContext first
            request(
                method = "DELETE",
                url = "$baseUrl/rest/v1/$table?$column=eq.$value",
                anonKey = anonKey,
                bearerToken = refreshed.accessToken,
                body = null
            )
        } else {
            first
        }
    }

    suspend fun upsertRest(table: String, jsonArrayBody: String): ApiResult<String> = withContext(Dispatchers.IO) {
        val baseUrl = credentialStore.getSupabaseUrl()
        val anonKey = credentialStore.getSupabaseAnonKey()
        val session = credentialStore.getSession() ?: return@withContext ApiResult.Error("No session")
        val first = request(
            method = "POST",
            url = "$baseUrl/rest/v1/$table",
            anonKey = anonKey,
            bearerToken = session.accessToken,
            body = jsonArrayBody,
            extraHeaders = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal")
        )
        if (first is ApiResult.Error && first.code == 401 && refreshSession()) {
            val refreshed = credentialStore.getSession() ?: return@withContext first
            request(
                method = "POST",
                url = "$baseUrl/rest/v1/$table",
                anonKey = anonKey,
                bearerToken = refreshed.accessToken,
                body = jsonArrayBody,
                extraHeaders = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal")
            )
        } else {
            first
        }
    }

    suspend fun fetchRest(table: String, query: String = "select=*"): ApiResult<String> = withContext(Dispatchers.IO) {
        val baseUrl = credentialStore.getSupabaseUrl()
        val anonKey = credentialStore.getSupabaseAnonKey()
        val session = credentialStore.getSession() ?: return@withContext ApiResult.Error("No session")
        val url = "$baseUrl/rest/v1/$table?$query"
        val first = request(
            method = "GET",
            url = url,
            anonKey = anonKey,
            bearerToken = session.accessToken,
            body = null
        )
        if (first is ApiResult.Error && first.code == 401 && refreshSession()) {
            val refreshed = credentialStore.getSession() ?: return@withContext first
            request(
                method = "GET",
                url = url,
                anonKey = anonKey,
                bearerToken = refreshed.accessToken,
                body = null
            )
        } else {
            first
        }
    }

    private fun refreshSession(): Boolean {
        val baseUrl = credentialStore.getSupabaseUrl()
        val anonKey = credentialStore.getSupabaseAnonKey()
        val current = credentialStore.getSession() ?: return false
        if (current.refreshToken.isBlank()) return false
        val body = """{"refresh_token":${quote(current.refreshToken)}}"""
        val resp = request(
            method = "POST",
            url = "$baseUrl/auth/v1/token?grant_type=refresh_token",
            anonKey = anonKey,
            bearerToken = null,
            body = body
        )
        if (resp !is ApiResult.Success) return false
        return try {
            val obj = json.parseToJsonElement(resp.data).jsonObject
            val newAccess = obj["access_token"]?.jsonPrimitive?.content ?: return false
            val newRefresh = obj["refresh_token"]?.jsonPrimitive?.content ?: current.refreshToken
            credentialStore.saveSession(current.copy(accessToken = newAccess, refreshToken = newRefresh))
            true
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun notifyBillSync(
        billNumber: String,
        customerName: String,
        grandTotalRupees: String,
        sourceDeviceCode: String
    ): ApiResult<String> = withContext(Dispatchers.IO) {
        val baseUrl = credentialStore.getSupabaseUrl()
        val anonKey = credentialStore.getSupabaseAnonKey()
        val session = credentialStore.getSession() ?: return@withContext ApiResult.Error("No session")
        val body = """{"billNumber":${quote(billNumber)},"customerName":${quote(customerName)},"grandTotalRupees":${quote(grandTotalRupees)},"sourceDeviceCode":${quote(sourceDeviceCode)}}"""
        request("POST", "$baseUrl/functions/v1/notify-bill-sync", anonKey, session.accessToken, body)
    }

    private fun parseEdgeError(raw: String): String {
        return try {
            val obj = json.parseToJsonElement(raw) as? JsonObject
            obj?.get("error")?.jsonPrimitive?.content ?: raw
        } catch (_: Throwable) {
            raw
        }
    }

    private fun quote(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private fun request(
        method: String,
        url: String,
        anonKey: String,
        bearerToken: String?,
        body: String?,
        extraHeaders: Map<String, String> = emptyMap()
    ): ApiResult<String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("apikey", anonKey)
                setRequestProperty("Content-Type", "application/json")
                if (!bearerToken.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $bearerToken")
                }
                for ((k, v) in extraHeaders) {
                    setRequestProperty(k, v)
                }
                if (body != null) {
                    doOutput = true
                    OutputStreamWriter(outputStream, Charsets.UTF_8).use { it.write(body) }
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val responseText = stream?.bufferedReader()?.use(BufferedReader::readText) ?: ""
            if (code in 200..299) {
                ApiResult.Success(responseText)
            } else {
                ApiResult.Error(responseText.ifBlank { "HTTP $code" }, code)
            }
        } catch (t: Throwable) {
            ApiResult.Error(t.message ?: "Network error")
        } finally {
            conn?.disconnect()
        }
    }
}
