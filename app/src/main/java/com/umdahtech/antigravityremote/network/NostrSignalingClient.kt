package com.umdahtech.antigravityremote.network

import android.util.Base64
import com.umdahtech.antigravityremote.domain.PcProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class NostrEncryptedEnvelope(
    val v: Int = 1,
    val alg: String = "aes-256-gcm",
    val iv: String = "",
    val tag: String = "",
    val ct: String = ""
)

@Serializable
data class DiscoveredEndpointsPayload(
    val pairId: String = "",
    val localUrl: String? = null,
    val tunnelUrl: String? = null,
    val funnelUrl: String? = null,
    val tailscaleUrl: String? = null,
    val updatedAt: String = ""
)

data class EndpointDiscoveryResult(
    val bestUrl: String?,
    val transportLabel: String,
    val serverOnline: Boolean,
    val daemonOnline: Boolean,
    val endpoints: DiscoveredEndpointsPayload?
)

sealed interface NostrFetchResult {
    data class Success(
        val payload: DiscoveredEndpointsPayload,
        val bestUrl: String
    ) : NostrFetchResult

    data class Failure(
        val stage: String,
        val message: String
    ) : NostrFetchResult
}

class NostrSignalingClient {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val wsClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .build()

    private val lastAcceptedTimestampByPair = mutableMapOf<String, Long>()

    suspend fun fetchAndDecryptForPairing(
        pairId: String,
        sharedSecretHex: String,
        relays: List<String> = emptyList()
    ): NostrFetchResult = withContext(Dispatchers.IO) {
        val targetRelays = relays.ifEmpty { DEFAULT_RELAYS }
        val results = coroutineScope {
            targetRelays.map { relay ->
                async { querySingleRelay(relay, pairId) }
            }.awaitAll()
        }

        val events = results.mapNotNull { it.event }
        if (events.isEmpty()) {
            val failures = results.mapNotNull { it.error }.distinct().take(2).joinToString("; ")
            val detail = if (failures.isNotBlank()) " ($failures)" else ""
            return@withContext NostrFetchResult.Failure(
                stage = "Relay connection",
                message = "No Nostr pairing event received across ${targetRelays.size} relays$detail."
            )
        }

        val newest = events.maxByOrNull { it.createdAt }!!
        val decrypted = runCatching {
            decryptAesGcm(newest.content, sharedSecretHex)
        }.getOrElse { err ->
            return@withContext NostrFetchResult.Failure(
                stage = "Decryption",
                message = "Could not decrypt Nostr event: ${err.message ?: "invalid sharedSecret or cipher"}"
            )
        }

        if (decrypted.pairId.isNotBlank() && decrypted.pairId != pairId) {
            return@withContext NostrFetchResult.Failure(
                stage = "Decryption",
                message = "Decrypted pairId mismatch (expected $pairId, got ${decrypted.pairId})."
            )
        }

        val bestUrl = listOfNotNull(
            decrypted.tunnelUrl,
            decrypted.funnelUrl,
            decrypted.localUrl,
            decrypted.tailscaleUrl
        ).map { it.trim().trimEnd('/') }.firstOrNull { it.isNotBlank() }

        if (bestUrl == null) {
            return@withContext NostrFetchResult.Failure(
                stage = "Relay payload",
                message = "Decrypted Nostr event contained no server URL."
            )
        }

        lastAcceptedTimestampByPair[pairId] = newest.createdAt
        NostrFetchResult.Success(payload = decrypted, bestUrl = bestUrl)
    }

    suspend fun discoverBestEndpoint(profile: PcProfile): EndpointDiscoveryResult = withContext(Dispatchers.IO) {
        val discovered = if (profile.hasNostrPairing) {
            fetchLatestEndpointsFromRelays(
                pairId = profile.pairId,
                sharedSecretHex = profile.sharedSecret,
                relays = profile.relays
            )
        } else {
            null
        }

        val candidates = buildList {
            discovered?.localUrl?.takeIf { it.isNotBlank() }?.let { add(it.trimEnd('/') to "LAN") }
            discovered?.tailscaleUrl?.takeIf { it.isNotBlank() }?.let { add(it.trimEnd('/') to "Tailscale") }
            discovered?.funnelUrl?.takeIf { it.isNotBlank() }?.let { add(it.trimEnd('/') to "Tailscale Funnel") }
            discovered?.tunnelUrl?.takeIf { it.isNotBlank() }?.let { add(it.trimEnd('/') to "Cloudflare Tunnel") }
            profile.localUrl.takeIf { it.isNotBlank() }?.let { add(it.trimEnd('/') to "LAN") }
            profile.tailscaleUrl.takeIf { it.isNotBlank() }?.let { add(it.trimEnd('/') to "Tailscale") }
            profile.funnelUrl.takeIf { it.isNotBlank() }?.let { add(it.trimEnd('/') to "Tailscale Funnel") }
            profile.tunnelUrl.takeIf { it.isNotBlank() }?.let { add(it.trimEnd('/') to "Cloudflare Tunnel") }
            profile.baseUrl.takeIf { it.isNotBlank() }?.let { add(it.trimEnd('/') to "Saved URL") }
        }.distinctBy { it.first }

        for ((candidateUrl, label) in candidates) {
            val status = probeDaemonStatus(candidateUrl, profile.apiKey)
            if (status != null) {
                return@withContext EndpointDiscoveryResult(
                    bestUrl = candidateUrl,
                    transportLabel = label,
                    serverOnline = status.serverOnline,
                    daemonOnline = true,
                    endpoints = discovered
                )
            }
        }

        EndpointDiscoveryResult(
            bestUrl = candidates.firstOrNull()?.first,
            transportLabel = candidates.firstOrNull()?.second ?: "Offline",
            serverOnline = false,
            daemonOnline = false,
            endpoints = discovered
        )
    }

    private suspend fun fetchLatestEndpointsFromRelays(
        pairId: String,
        sharedSecretHex: String,
        relays: List<String> = emptyList()
    ): DiscoveredEndpointsPayload? = coroutineScope {
        val targetRelays = relays.ifEmpty { DEFAULT_RELAYS }
        val events = targetRelays.map { relay ->
            async { querySingleRelay(relay, pairId).event }
        }.awaitAll().filterNotNull()

        val newest = events.maxByOrNull { it.createdAt } ?: return@coroutineScope null
        val prevSeen = lastAcceptedTimestampByPair[pairId] ?: 0L
        if (newest.createdAt < prevSeen) return@coroutineScope null

        val decrypted = runCatching {
            decryptAesGcm(newest.content, sharedSecretHex)
        }.getOrNull() ?: return@coroutineScope null

        if (decrypted.pairId.isNotBlank() && decrypted.pairId != pairId) return@coroutineScope null

        val updatedEpochSec = runCatching {
            Instant.parse(decrypted.updatedAt).epochSecond
        }.getOrDefault(newest.createdAt)
        val nowSec = System.currentTimeMillis() / 1000L
        if (nowSec - updatedEpochSec > 7 * 24 * 3600L) return@coroutineScope null

        lastAcceptedTimestampByPair[pairId] = newest.createdAt
        decrypted
    }

    private data class RawNostrEvent(val createdAt: Long, val content: String)
    private data class RelayQueryResult(val event: RawNostrEvent?, val error: String?)

    private fun querySingleRelay(relayUrl: String, pairId: String): RelayQueryResult {
        val latch = CountDownLatch(1)
        var bestEvent: RawNostrEvent? = null
        var errorMsg: String? = null
        val subId = UUID.randomUUID().toString().take(12)

        val request = runCatching { Request.Builder().url(relayUrl).build() }
            .getOrElse { return RelayQueryResult(null, "invalid relay URL: $relayUrl") }

        val ws = wsClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val reqMsg = """["REQ","$subId",{"kinds":[30078],"#d":["ag-remote:$pairId"],"limit":5}]"""
                    webSocket.send(reqMsg)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    runCatching {
                        val arr = json.parseToJsonElement(text).jsonArray
                        val type = arr.getOrNull(0)?.jsonPrimitive?.content
                        if (type == "EVENT" && arr.size >= 3) {
                            val ev = arr[2].jsonObject
                            val createdAt = ev["created_at"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                            val content = ev["content"]?.jsonPrimitive?.content.orEmpty()
                            if (content.isNotBlank() && (bestEvent == null || createdAt > bestEvent!!.createdAt)) {
                                bestEvent = RawNostrEvent(createdAt, content)
                            }
                        } else if (type == "EOSE") {
                            webSocket.close(1000, "done")
                            latch.countDown()
                        }
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    errorMsg = t.message ?: "connection failed"
                    latch.countDown()
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    latch.countDown()
                }
            }
        )

        val completed = latch.await(5000, TimeUnit.MILLISECONDS)
        ws.cancel()
        if (!completed && bestEvent == null && errorMsg == null) {
            errorMsg = "timed out"
        }
        return RelayQueryResult(bestEvent, errorMsg)
    }

    private fun decryptAesGcm(encryptedJson: String, sharedSecretHex: String): DiscoveredEndpointsPayload {
        val env = json.decodeFromString<NostrEncryptedEnvelope>(encryptedJson)
        val keyBytes = hexToBytes(sharedSecretHex)
        val ivBytes = Base64.decode(env.iv, Base64.DEFAULT)
        val tagBytes = Base64.decode(env.tag, Base64.DEFAULT)
        val ctBytes = Base64.decode(env.ct, Base64.DEFAULT)
        val combined = ByteArray(ctBytes.size + tagBytes.size).apply {
            System.arraycopy(ctBytes, 0, this, 0, ctBytes.size)
            System.arraycopy(tagBytes, 0, this, ctBytes.size, tagBytes.size)
        }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, ivBytes))
        val plain = String(cipher.doFinal(combined), Charsets.UTF_8)
        return json.decodeFromString<DiscoveredEndpointsPayload>(plain)
    }

    private fun probeDaemonStatus(baseUrl: String, apiKey: String): DaemonStatusResponse? {
        return runCatching {
            val req = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/api/daemon/status")
                .header("Authorization", "Bearer $apiKey")
                .header("x-api-key", apiKey)
                .get()
                .build()
            probeClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val raw = res.body?.string().orEmpty()
                json.decodeFromString<DaemonStatusResponse>(raw)
            }
        }.getOrNull()
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        require(clean.length % 2 == 0 && clean.isNotEmpty()) { "Invalid hex sharedSecret" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    companion object {
        val DEFAULT_RELAYS = listOf(
            "wss://relay.damus.io",
            "wss://nos.lol",
            "wss://relay.snort.social"
        )
    }
}
