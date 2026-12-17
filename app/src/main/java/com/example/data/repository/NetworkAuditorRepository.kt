package com.example.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class EndpointHealthResult(
    val url: String,
    val statusCode: Int,
    val latencyMs: Long,
    val serverHeader: String,
    val payloadBytes: Int,
    val ok: Boolean,
    val error: String? = null
)

data class PortProbeResult(
    val port: Int,
    val service: String,
    val open: Boolean
)

class NetworkAuditorRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun checkEndpointHealth(rawUrl: String): EndpointHealthResult = withContext(Dispatchers.IO) {
        val clean = rawUrl.trim().let {
            if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
        }
        val t0 = System.nanoTime()
        try {
            val req = Request.Builder()
                .url(clean)
                .header("User-Agent", "Ultron-Watchtower/4.0")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val ms = (System.nanoTime() - t0) / 1_000_000L
                val bytes = resp.body?.bytes()?.size ?: 0
                EndpointHealthResult(
                    url = clean,
                    statusCode = resp.code,
                    latencyMs = ms,
                    serverHeader = resp.header("Server") ?: "Hidden",
                    payloadBytes = bytes,
                    ok = resp.code in 200..399
                )
            }
        } catch (e: Exception) {
            val ms = (System.nanoTime() - t0) / 1_000_000L
            EndpointHealthResult(
                url = clean,
                statusCode = 0,
                latencyMs = ms,
                serverHeader = "N/A",
                payloadBytes = 0,
                ok = false,
                error = e.localizedMessage ?: "Unreachable"
            )
        }
    }

    suspend fun inspectSslCertificate(rawHost: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val host = rawHost.trim()
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore("/")
                .substringBefore(":")
            require(host.isNotBlank()) { "Enter a valid domain (e.g. github.com)." }

            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            (factory.createSocket(host, 443) as SSLSocket).use { socket ->
                socket.soTimeout = 6000
                socket.startHandshake()
                val session = socket.session
                val cert = session.peerCertificates.firstOrNull() as? X509Certificate
                    ?: return@withContext Result.failure(IllegalStateException("No X509 certificate presented."))

                val now = Date()
                val daysLeft = ((cert.notAfter.time - now.time) / (1000L * 60L * 60L * 24L))
                val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm z", Locale.US)
                val summary = buildString {
                    appendLine("SSL/TLS AUDIT — $host:443")
                    appendLine("• Protocol: ${session.protocol}")
                    appendLine("• Cipher: ${session.cipherSuite}")
                    appendLine("• Subject: ${cert.subjectX500Principal.name}")
                    appendLine("• Issuer: ${cert.issuerX500Principal.name}")
                    appendLine("• Expires: ${fmt.format(cert.notAfter)} ($daysLeft days left)")
                    append("• Status: ${if (daysLeft > 30) "ACTIVE & HARDENED" else if (daysLeft >= 0) "EXPIRING SOON" else "EXPIRED"}")
                }
                Result.success(summary)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun scanTargetPorts(rawHost: String): Result<List<PortProbeResult>> = withContext(Dispatchers.IO) {
        try {
            val host = rawHost.trim()
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore("/")
                .substringBefore(":")
            require(host.isNotBlank()) { "Target host required." }
            val resolvedIp = InetAddress.getByName(host).hostAddress ?: host

            val results = coroutineScope {
                COMMON_PORTS.map { (port, label) ->
                    async {
                        val isOpen = try {
                            Socket().use { s ->
                                s.connect(InetSocketAddress(resolvedIp, port), 450)
                                true
                            }
                        } catch (_: Exception) {
                            false
                        }
                        PortProbeResult(port, label, isOpen)
                    }
                }.awaitAll()
            }
            Result.success(results)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun inspectGitHubRepo(repoInput: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val slug = repoInput.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .trim('/')
            require('/' in slug) { "Specify repository as owner/repo (e.g. google/gson)." }

            val req = Request.Builder()
                .url("https://api.github.com/repos/$slug")
                .header("Accept", "application/vnd.github.v3+json")
                .header("User-Agent", "Ultron-Watchtower/4.0")
                .get()
                .build()

            val repoJson = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("GitHub HTTP ${resp.code}"))
                }
                JSONObject(resp.body?.string().orEmpty())
            }

            val commitReq = Request.Builder()
                .url("https://api.github.com/repos/$slug/commits?per_page=1")
                .header("Accept", "application/vnd.github.v3+json")
                .header("User-Agent", "Ultron-Watchtower/4.0")
                .get()
                .build()

            val latestCommit = runCatching {
                client.newCall(commitReq).execute().use { resp ->
                    if (!resp.isSuccessful) return@use ""
                    val arr = JSONArray(resp.body?.string().orEmpty())
                    if (arr.length() == 0) return@use ""
                    val c = arr.getJSONObject(0)
                    val sha = c.optString("sha", "").take(7)
                    val msg = c.optJSONObject("commit")?.optString("message", "")?.lineSequence()?.firstOrNull().orEmpty()
                    val author = c.optJSONObject("commit")?.optJSONObject("author")?.optString("name", "Unknown").orEmpty()
                    "[$sha] $author: $msg"
                }
            }.getOrDefault("")

            val report = buildString {
                appendLine("GITHUB WATCHTOWER — ${repoJson.optString("full_name", slug)}")
                appendLine("• Stars: ${repoJson.optInt("stargazers_count")} | Forks: ${repoJson.optInt("forks_count")}")
                appendLine("• Open Issues: ${repoJson.optInt("open_issues_count")} | Branch: ${repoJson.optString("default_branch", "main")}")
                appendLine("• Updated: ${repoJson.optString("pushed_at", "").take(10)}")
                if (latestCommit.isNotBlank()) {
                    append("• Latest Commit: $latestCommit")
                }
            }
            Result.success(report.trim())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        val COMMON_PORTS = listOf(
            21 to "FTP",
            22 to "SSH",
            53 to "DNS",
            80 to "HTTP",
            443 to "HTTPS",
            3000 to "Dev Server",
            3306 to "MySQL",
            5432 to "PostgreSQL",
            6379 to "Redis",
            8000 to "Ultron Bridge",
            8080 to "HTTP Alt",
            11434 to "Ollama API"
        )
    }
}
