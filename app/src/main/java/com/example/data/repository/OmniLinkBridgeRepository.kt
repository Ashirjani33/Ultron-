package com.example.data.repository

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class OmniLinkBridgeRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) throw IllegalArgumentException("Desktop bridge URL is not configured.")
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    /**
     * Mirrors Python dashboard/server.py AES-256-CBC payload encryption:
     * key = SHA-256(sessionKey + "ULTRON-DASHBOARD-v1"), payload = Base64(IV[16] + ciphertext).
     */
    private fun encryptPayloadIfKeyed(plainJson: String, sessionKey: String): String {
        val keyStr = sessionKey.trim()
        if (keyStr.isEmpty()) return plainJson
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((keyStr + "ULTRON-DASHBOARD-v1").toByteArray(Charsets.UTF_8))
        val iv = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(digest, "AES"), IvParameterSpec(iv))
        val encrypted = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
        val b64 = Base64.encodeToString(combined, Base64.NO_WRAP)
        return JSONObject().put("enc", b64).toString()
    }

    suspend fun pingHealth(baseUrl: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val url = "${normalizeBaseUrl(baseUrl)}/api/health"
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Bridge HTTP ${resp.code}"))
                }
                val body = resp.body?.string().orEmpty()
                Result.success(body.ifEmpty { "Online" })
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendCommand(baseUrl: String, sessionKey: String, command: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val url = "${normalizeBaseUrl(baseUrl)}/api/command"
                val payload = if (sessionKey.isNotBlank()) {
                    encryptPayloadIfKeyed(command, sessionKey)
                } else {
                    JSONObject().put("text", command).toString()
                }
                val req = Request.Builder()
                    .url(url)
                    .post(payload.toRequestBody(jsonMedia))
                    .apply {
                        if (sessionKey.isNotBlank()) header("X-Session-Key", sessionKey.trim())
                    }
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("Bridge HTTP ${resp.code}"))
                    }
                    Result.success(resp.body?.string().orEmpty().ifEmpty { "Command dispatched." })
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun sendPcControl(baseUrl: String, sessionKey: String, action: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val url = "${normalizeBaseUrl(baseUrl)}/api/pc-control"
                val rawJson = JSONObject().put("action", action).toString()
                val payload = encryptPayloadIfKeyed(rawJson, sessionKey)
                val req = Request.Builder()
                    .url(url)
                    .post(payload.toRequestBody(jsonMedia))
                    .apply {
                        if (sessionKey.isNotBlank()) header("X-Session-Key", sessionKey.trim())
                    }
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("PC control HTTP ${resp.code}"))
                    }
                    Result.success("Dispatched PC action: $action")
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun syncClipboard(baseUrl: String, sessionKey: String, text: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val url = "${normalizeBaseUrl(baseUrl)}/api/clipboard"
                val rawJson = JSONObject().put("text", text).toString()
                val payload = encryptPayloadIfKeyed(rawJson, sessionKey)
                val req = Request.Builder()
                    .url(url)
                    .post(payload.toRequestBody(jsonMedia))
                    .apply {
                        if (sessionKey.isNotBlank()) header("X-Session-Key", sessionKey.trim())
                    }
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("Clipboard HTTP ${resp.code}"))
                    }
                    Result.success("Clipboard synced to desktop.")
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchClipboard(baseUrl: String, sessionKey: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val url = "${normalizeBaseUrl(baseUrl)}/api/clipboard"
                val req = Request.Builder()
                    .url(url)
                    .get()
                    .apply {
                        if (sessionKey.isNotBlank()) header("X-Session-Key", sessionKey.trim())
                    }
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("Clipboard read HTTP ${resp.code}"))
                    }
                    val body = resp.body?.string().orEmpty()
                    val text = runCatching { JSONObject(body).optString("text", "") }.getOrDefault(body)
                    Result.success(text)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun wakeWorkstation(baseUrl: String, sessionKey: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val url = "${normalizeBaseUrl(baseUrl)}/api/wake"
                val req = Request.Builder()
                    .url(url)
                    .post("{}".toRequestBody(jsonMedia))
                    .apply {
                        if (sessionKey.isNotBlank()) header("X-Session-Key", sessionKey.trim())
                    }
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("Wake HTTP ${resp.code}"))
                    }
                    Result.success("Wake signal transmitted to workstation.")
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun uploadPhoneVision(
        baseUrl: String,
        sessionKey: String,
        bitmap: Bitmap,
        prompt: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val url = "${normalizeBaseUrl(baseUrl)}/api/phone-vision"
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
            val bytes = stream.toByteArray()
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "image",
                    "vision_frame.jpg",
                    bytes.toRequestBody("image/jpeg".toMediaType())
                )
                .addFormDataPart("prompt", prompt.ifBlank { "Analyze this frame." })
                .build()
            val req = Request.Builder()
                .url(url)
                .post(body)
                .apply {
                    if (sessionKey.isNotBlank()) header("X-Session-Key", sessionKey.trim())
                }
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Vision relay HTTP ${resp.code}"))
                }
                Result.success(resp.body?.string().orEmpty().ifEmpty { "Frame relayed to desktop." })
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
