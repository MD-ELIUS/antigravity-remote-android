package com.umdahtech.antigravityremote.domain

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class PcProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val isCustomName: Boolean = false,
    val baseUrl: String,
    val apiKey: String,
    val pairId: String = "",
    val sharedSecret: String = "",
    val nostrPrivKey: String = "",
    val relays: List<String> = emptyList(),
    val tunnelUrl: String = "",
    val funnelUrl: String = "",
    val localUrl: String = "",
    val tailscaleUrl: String = "",
    val sshHost: String = "",
    val sshPort: Int = 22,
    val sshUser: String = "",
    val sshPassword: String = "",
    val sshPrivateKey: String = "",
    val sshPassphrase: String = "",
    val connectionMode: String = "cloudflare_quick",
    val recoveryStartCommand: String = "ag-remote start -d",
    val lastConnectedAt: Long = System.currentTimeMillis()
) {
    val hasTunnelConfig: Boolean
        get() = baseUrl.isNotBlank() && apiKey.isNotBlank()

    val hasNostrPairing: Boolean
        get() = pairId.isNotBlank() && sharedSecret.isNotBlank() && apiKey.isNotBlank()

    val hasSshConfig: Boolean
        get() = sshHost.isNotBlank() && sshUser.isNotBlank() &&
            (sshPassword.isNotBlank() || sshPrivateKey.isNotBlank())

    val displayHost: String
        get() = baseUrl.removePrefix("https://").removePrefix("http://").substringBefore("/")
}

data class PcLiveStatus(
    val daemonOnline: Boolean = false,
    val serverOnline: Boolean = false,
    val tunnelOnline: Boolean = false,
    val cdpReachable: Boolean = false,
    val sshReachable: Boolean = false,
    val checking: Boolean = false
)
