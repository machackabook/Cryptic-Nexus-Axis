package com.hub.dependabot.data

import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Authenticated HTTPS client for the Defi NEXUS NetSec gateway.
 * The bearer token is supplied per call and is never persisted by this client.
 */
object NexusMiningApi {
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 10_000

    suspend fun netsecStatus(baseUrl: String, bearerToken: String): String =
        request(baseUrl, bearerToken, "/api/nexus/netsec/status")

    suspend fun miningProfiles(baseUrl: String, bearerToken: String): String =
        request(baseUrl, bearerToken, "/api/nexus/mining/profiles")

    suspend fun runArxRoundtrip(
        baseUrl: String,
        bearerToken: String,
        initialWordsHex: String = "0123456789abcdef".repeat(4)
    ): String {
        val body = JSONObject().put("initialWordsHex", initialWordsHex)
        return request(baseUrl, bearerToken, "/api/nexus/solver/arx-roundtrip", "POST", body.toString())
    }

    suspend fun solveHccgnCycle(
        baseUrl: String,
        bearerToken: String,
        startVertex: Int = 0
    ): String {
        val body = JSONObject().put("startVertex", startVertex)
        return request(baseUrl, bearerToken, "/api/nexus/solver/hccgn-cycle", "POST", body.toString())
    }

    private suspend fun request(
        baseUrl: String,
        bearerToken: String,
        path: String,
        method: String = "GET",
        body: String? = null
    ): String = withContext(Dispatchers.IO) {
        val normalized = baseUrl.trim().trimEnd('/')
        require(normalized.startsWith("https://", ignoreCase = true)) {
            "NEXUS requires an HTTPS endpoint. Use the private Tailscale Serve URL."
        }
        require(bearerToken.isNotBlank()) { "NEXUS bearer token is required." }

        val connection = (URL(normalized + path).openConnection() as HttpsURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer $bearerToken")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }

        try {
            if (body != null) {
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val payload = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                throw IOException("NEXUS gateway HTTP $status: $payload")
            }
            payload
        } finally {
            connection.disconnect()
        }
    }
}
