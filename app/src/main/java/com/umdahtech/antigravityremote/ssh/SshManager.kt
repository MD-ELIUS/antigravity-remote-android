package com.umdahtech.antigravityremote.ssh

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.umdahtech.antigravityremote.domain.PcProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Properties

data class SshCommandResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String
) {
    val combinedOutput: String
        get() = listOf(stdout.trim(), stderr.trim())
            .filter { it.isNotEmpty() }
            .joinToString("\n")
}

data class TunnelRecoveryResult(
    val commandOutput: String,
    val discoveredUrl: String?,
    val discoveredApiKey: String?
)

class SshManager {

    suspend fun isPortReachable(host: String, port: Int, timeoutMs: Int = 2500): Boolean =
        withContext(Dispatchers.IO) {
            if (host.isBlank()) return@withContext false
            runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host.trim(), port), timeoutMs)
                    true
                }
            }.getOrDefault(false)
        }

    suspend fun executeCommand(
        profile: PcProfile,
        command: String,
        timeoutMs: Int = 20000
    ): Result<SshCommandResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(profile.sshHost.isNotBlank() && profile.sshUser.isNotBlank()) {
                "SSH host and username are required. Edit PC profile to configure SSH."
            }
            require(profile.sshPassword.isNotBlank() || profile.sshPrivateKey.isNotBlank()) {
                "SSH password or private key is required."
            }

            val session = createConnectedSession(profile, timeoutMs)
            try {
                runExecChannel(session, command, timeoutMs)
            } finally {
                session.disconnect()
            }
        }
    }

    /**
     * Starts the profile's mode-specific `recoveryStartCommand` over SSH, waits briefly for startup,
     * and for `cloudflare_quick` reads `ag-remote logs` to extract the new Tunnel URL and API key.
     */
    suspend fun startAgRemoteAndParseLogs(profile: PcProfile): Result<TunnelRecoveryResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val recoveryCmd = profile.recoveryStartCommand.ifBlank { "ag-remote start --tunnel" }
                val startRes = executeCommand(profile, recoveryCmd, timeoutMs = 25000)
                    .getOrThrow()

                if (profile.connectionMode != "cloudflare_quick") {
                    delay(1500)
                    return@runCatching TunnelRecoveryResult(
                        commandOutput = startRes.combinedOutput.ifBlank { "$recoveryCmd executed (exit ${startRes.exitCode})." },
                        discoveredUrl = null,
                        discoveredApiKey = null
                    )
                }

                // Give cloudflared a moment to flush daemon-status.json and daemon.log
                delay(3500)

                val statusRes = executeCommand(
                    profile,
                    "type \"%USERPROFILE%\\.antigravity-remote\\daemon-status.json\" 2>nul || cat ~/.antigravity-remote/daemon-status.json 2>/dev/null",
                    timeoutMs = 15000
                ).getOrElse { SshCommandResult(1, "", "") }

                val logsRes = if (TUNNEL_URL_REGEX.containsMatchIn(statusRes.combinedOutput)) {
                    SshCommandResult(0, "", "")
                } else {
                    executeCommand(profile, "ag-remote logs", timeoutMs = 15000)
                        .getOrElse { SshCommandResult(1, "", it.message.orEmpty()) }
                }

                val fullOutput = listOf(startRes.combinedOutput, statusRes.combinedOutput, logsRes.combinedOutput)
                    .filter { it.isNotBlank() }
                    .joinToString("\n\n")

                val pairingMatch = PAIRING_URL_REGEX.findAll(fullOutput).lastOrNull()
                val discoveredUrl: String?
                val discoveredKey: String?

                if (pairingMatch != null) {
                    discoveredUrl = pairingMatch.groupValues[1].trimEnd('/')
                    discoveredKey = pairingMatch.groupValues[2]
                } else {
                    discoveredUrl = TUNNEL_URL_REGEX.findAll(fullOutput).lastOrNull()?.value?.trimEnd('/')
                    discoveredKey = API_KEY_REGEX.findAll(fullOutput).lastOrNull()?.groupValues?.getOrNull(1)
                }

                TunnelRecoveryResult(
                    commandOutput = fullOutput.ifBlank { "$recoveryCmd executed (exit ${startRes.exitCode})." },
                    discoveredUrl = discoveredUrl,
                    discoveredApiKey = discoveredKey
                )
            }
        }

    private fun createConnectedSession(profile: PcProfile, timeoutMs: Int): Session {
        val jsch = JSch()
        if (profile.sshPrivateKey.isNotBlank()) {
            val keyBytes = profile.sshPrivateKey.toByteArray(Charsets.UTF_8)
            val passphraseBytes = profile.sshPassphrase
                .takeIf { it.isNotEmpty() }
                ?.toByteArray(Charsets.UTF_8)
            jsch.addIdentity("antigravity-key", keyBytes, null, passphraseBytes)
        }

        val session = jsch.getSession(profile.sshUser.trim(), profile.sshHost.trim(), profile.sshPort)
        if (profile.sshPassword.isNotBlank()) {
            session.setPassword(profile.sshPassword)
        }

        val config = Properties().apply {
            put("StrictHostKeyChecking", "no")
            put("PreferredAuthentications", "publickey,password,keyboard-interactive")
        }
        session.setConfig(config)
        session.connect(timeoutMs)
        return session
    }

    private fun runExecChannel(session: Session, command: String, timeoutMs: Int): SshCommandResult {
        val channel = session.openChannel("exec") as ChannelExec
        channel.setCommand(command)
        channel.setInputStream(null)

        val stdoutStream = ByteArrayOutputStream()
        val stderrStream = ByteArrayOutputStream()
        val inputStream = channel.inputStream
        val errStream = channel.errStream

        channel.connect(timeoutMs)

        val buffer = ByteArray(4096)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            while (inputStream.available() > 0) {
                val read = inputStream.read(buffer, 0, buffer.size)
                if (read < 0) break
                stdoutStream.write(buffer, 0, read)
            }
            while (errStream.available() > 0) {
                val read = errStream.read(buffer, 0, buffer.size)
                if (read < 0) break
                stderrStream.write(buffer, 0, read)
            }
            if (channel.isClosed) {
                if (inputStream.available() > 0 || errStream.available() > 0) continue
                break
            }
            if (System.currentTimeMillis() > deadline) {
                channel.disconnect()
                error("SSH command timed out after ${timeoutMs / 1000}s")
            }
            Thread.sleep(50)
        }

        val exitCode = channel.exitStatus
        channel.disconnect()

        return SshCommandResult(
            exitCode = exitCode,
            stdout = stdoutStream.toString(Charsets.UTF_8.name()),
            stderr = stderrStream.toString(Charsets.UTF_8.name())
        )
    }

    companion object {
        private val TUNNEL_URL_REGEX = Regex("""https://[a-zA-Z0-9-]+\.trycloudflare\.com""")
        private val PAIRING_URL_REGEX = Regex("""(https://[a-zA-Z0-9-]+\.trycloudflare\.com)/\?key=([a-zA-Z0-9%._-]+)""")
        private val API_KEY_REGEX = Regex("""(?i)key=([a-zA-Z0-9%._-]+)""")
    }
}
