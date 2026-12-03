package com.umdahtech.antigravityremote.domain

import android.net.Uri
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI

sealed interface PairingResult {
    data class Success(
        val profile: PcProfile,
        val hasSshDetails: Boolean,
        val needsNostrFetch: Boolean = false,
        val requiresOtp: Boolean = false
    ) : PairingResult

    data class Failure(val reason: String) : PairingResult
}

@Serializable
private data class EnhancedQrPayload(
    val pairId: String? = null,
    val secret: String? = null,
    val sharedSecret: String? = null,
    val nostrPrivKey: String? = null,
    val relays: List<String>? = null,
    val url: String? = null,
    val tunnelUrl: String? = null,
    val funnelUrl: String? = null,
    val localUrl: String? = null,
    val tailscaleUrl: String? = null,
    val baseUrl: String? = null,
    val key: String? = null,
    val apiKey: String? = null,
    val requiresOtp: Boolean = false,
    val name: String? = null,
    val sshHost: String? = null,
    val host: String? = null,
    val sshPort: Int? = null,
    val port: Int? = null,
    val sshUser: String? = null,
    val user: String? = null,
    val sshPassword: String? = null,
    val sshPrivateKey: String? = null
)

object PairingParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parse(rawInput: String): PairingResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return PairingResult.Failure("JSON parse failed: Scanned QR code is empty.")
        }

        if (trimmed.startsWith("{")) {
            return parseJsonPayload(trimmed)
        }

        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return parseUriPayload(trimmed)
        }

        return PairingResult.Failure(
            "Unsupported QR format. Expected an Antigravity pairing URL or JSON payload."
        )
    }

    private fun parseJsonPayload(rawJson: String): PairingResult {
        val payload = runCatching {
            json.decodeFromString<EnhancedQrPayload>(rawJson)
        }.getOrElse { err ->
            return PairingResult.Failure("JSON parse failed: ${err.message}")
        }

        val pairId = payload.pairId.orEmpty().trim()
        val secret = (payload.sharedSecret ?: payload.secret).orEmpty().trim()
        val nostrPrivKey = payload.nostrPrivKey.orEmpty().trim()
        val relays = payload.relays?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

        val tunnelUrl = payload.tunnelUrl?.trim()?.let { normalizeBaseUrl(it.substringBefore("?")) }.orEmpty()
        val funnelUrl = payload.funnelUrl?.trim()?.let { normalizeBaseUrl(it.substringBefore("?")) }.orEmpty()
        val tailscaleUrl = payload.tailscaleUrl?.trim()?.let { normalizeBaseUrl(it.substringBefore("?")) }.orEmpty()
        val localUrl = payload.localUrl?.trim()?.let { normalizeBaseUrl(it.substringBefore("?")) }.orEmpty()
        val rawFallbackUrl = (payload.url ?: payload.baseUrl)?.trim().orEmpty()

        val preferredDirectUrl = listOf(tunnelUrl, funnelUrl, localUrl, tailscaleUrl, rawFallbackUrl)
            .firstOrNull { it.isNotBlank() }
            .orEmpty()

        val uriKey = if (preferredDirectUrl.isNotEmpty()) extractQueryParam(preferredDirectUrl, "key") else null
        val apiKey = (payload.apiKey ?: payload.key ?: uriKey).orEmpty().trim()
        val requiresOtp = payload.requiresOtp || apiKey.isEmpty()

        if (apiKey.isEmpty() && !payload.requiresOtp && pairId.isEmpty()) {
            return PairingResult.Failure("JSON parse failed: Pairing payload is missing 'apiKey'.")
        }

        val cleanBaseUrl = if (preferredDirectUrl.isNotEmpty()) {
            val parsedUri = runCatching { URI(preferredDirectUrl) }.getOrNull()
            normalizeBaseUrl(
                if (parsedUri != null && parsedUri.scheme != null && parsedUri.authority != null) {
                    "${parsedUri.scheme}://${parsedUri.authority}${parsedUri.path.orEmpty()}"
                } else {
                    preferredDirectUrl.substringBefore("?")
                }
            )
        } else {
            ""
        }

        val sshHost = (payload.sshHost ?: payload.host).orEmpty().trim()
        val sshPort = payload.sshPort ?: payload.port ?: 22
        val sshUser = (payload.sshUser ?: payload.user).orEmpty().trim()
        val sshPassword = payload.sshPassword.orEmpty()
        val sshPrivateKey = payload.sshPrivateKey.orEmpty()

        val name = payload.name?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (cleanBaseUrl.isNotEmpty()) deriveNameFromUrl(cleanBaseUrl, sshHost) else "Antigravity PC"

        val hasNostr = pairId.isNotEmpty() && secret.isNotEmpty()
        if (cleanBaseUrl.isEmpty() && !hasNostr) {
            return PairingResult.Failure("JSON parse failed: Missing direct URL and Nostr 'pairId'/'sharedSecret'.")
        }

        val profile = PcProfile(
            name = name,
            baseUrl = cleanBaseUrl,
            apiKey = apiKey,
            pairId = pairId,
            sharedSecret = secret,
            nostrPrivKey = nostrPrivKey,
            relays = relays,
            tunnelUrl = tunnelUrl,
            funnelUrl = funnelUrl,
            localUrl = localUrl,
            tailscaleUrl = tailscaleUrl,
            sshHost = sshHost,
            sshPort = sshPort.coerceIn(1, 65535),
            sshUser = sshUser,
            sshPassword = sshPassword,
            sshPrivateKey = sshPrivateKey
        )

        return PairingResult.Success(
            profile = profile,
            hasSshDetails = hasNostr || (sshHost.isNotEmpty() && sshUser.isNotEmpty()),
            needsNostrFetch = cleanBaseUrl.isEmpty() && hasNostr,
            requiresOtp = requiresOtp
        )
    }

    private fun parseUriPayload(rawUri: String): PairingResult {
        val uri = runCatching { Uri.parse(rawUri) }.getOrElse {
            return PairingResult.Failure("Malformed pairing URL.")
        }

        val scheme = uri.scheme?.lowercase()
        val host = uri.host
        if (scheme !in setOf("http", "https") || host.isNullOrBlank()) {
            return PairingResult.Failure("Invalid pairing URL host or scheme.")
        }

        val portPart = if (uri.port != -1) ":${uri.port}" else ""
        val pathPart = uri.path?.trimEnd('/').orEmpty()
        val cleanBaseUrl = normalizeBaseUrl("$scheme://$host$portPart$pathPart")

        val apiKey = uri.getQueryParameter("key")?.trim()
            ?: uri.getQueryParameter("apiKey")?.trim()
            ?: ""
        val pairFlag = uri.getQueryParameter("pair")?.trim()
        val requiresOtp = pairFlag == "1" || pairFlag.equals("true", ignoreCase = true) || apiKey.isEmpty()
        if (apiKey.isEmpty() && !requiresOtp) {
            return PairingResult.Failure("Pairing URL is missing the 'key' query parameter.")
        }

        val sshHost = uri.getQueryParameter("sshHost")?.trim().orEmpty()
        val sshPort = uri.getQueryParameter("sshPort")?.toIntOrNull()?.coerceIn(1, 65535) ?: 22
        val sshUser = uri.getQueryParameter("sshUser")?.trim().orEmpty()
        val name = uri.getQueryParameter("name")?.trim()?.takeIf { it.isNotEmpty() }
            ?: deriveNameFromUrl(cleanBaseUrl, sshHost)

        val profile = PcProfile(
            name = name,
            baseUrl = cleanBaseUrl,
            apiKey = apiKey,
            sshHost = sshHost,
            sshPort = sshPort,
            sshUser = sshUser
        )

        return PairingResult.Success(
            profile = profile,
            hasSshDetails = sshHost.isNotEmpty() && sshUser.isNotEmpty(),
            needsNostrFetch = false,
            requiresOtp = requiresOtp
        )
    }

    private fun normalizeBaseUrl(url: String): String = url.trim().trimEnd('/')

    private fun extractQueryParam(url: String, param: String): String? {
        return runCatching { Uri.parse(url).getQueryParameter(param) }.getOrNull()
    }

    private fun deriveNameFromUrl(baseUrl: String, sshHost: String): String {
        val host = runCatching { URI(baseUrl).host }.getOrNull().orEmpty()
        return when {
            host.endsWith(".trycloudflare.com") -> "PC (${host.substringBefore(".trycloudflare.com").take(12)})"
            host.isNotBlank() -> host
            sshHost.isNotBlank() -> sshHost
            else -> "Antigravity PC"
        }
    }
}
