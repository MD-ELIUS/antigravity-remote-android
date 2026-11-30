package com.umdahtech.antigravityremote.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.umdahtech.antigravityremote.domain.PcProfile

@Composable
fun SshConfigDialog(
    initialProfile: PcProfile,
    title: String = "Configure SSH & PC Profile",
    skipLabel: String? = null,
    onDismiss: () -> Unit,
    onSave: (PcProfile) -> Unit
) {
    var name by remember(initialProfile) { mutableStateOf(initialProfile.name) }
    var baseUrl by remember(initialProfile) { mutableStateOf(initialProfile.baseUrl) }
    var apiKey by remember(initialProfile) { mutableStateOf(initialProfile.apiKey) }
    var sshHost by remember(initialProfile) { mutableStateOf(initialProfile.sshHost) }
    var sshPort by remember(initialProfile) { mutableStateOf(initialProfile.sshPort.toString()) }
    var sshUser by remember(initialProfile) { mutableStateOf(initialProfile.sshUser) }
    var sshPassword by remember(initialProfile) { mutableStateOf(initialProfile.sshPassword) }
    var sshPrivateKey by remember(initialProfile) { mutableStateOf(initialProfile.sshPrivateKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("PC Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Tunnel / Server URL") },
                    placeholder = { Text("https://xxxx.trycloudflare.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = sshHost,
                        onValueChange = { sshHost = it },
                        label = { Text("SSH Host / Tailscale IP") },
                        placeholder = { Text("100.x.y.z") },
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = sshPort,
                        onValueChange = { sshPort = it.filter(Char::isDigit) },
                        label = { Text("Port") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = sshUser,
                    onValueChange = { sshUser = it },
                    label = { Text("SSH Username") },
                    placeholder = { Text("HP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sshPassword,
                    onValueChange = { sshPassword = it },
                    label = { Text("SSH Password (optional if using key)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sshPrivateKey,
                    onValueChange = { sshPrivateKey = it },
                    label = { Text("SSH Private Key PEM (optional)") },
                    placeholder = { Text("-----BEGIN OPENSSH PRIVATE KEY-----") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val port = sshPort.toIntOrNull()?.coerceIn(1, 65535) ?: 22
                    onSave(
                        initialProfile.copy(
                            name = name.trim().ifBlank { "Antigravity PC" },
                            baseUrl = baseUrl.trim().trimEnd('/'),
                            apiKey = apiKey.trim(),
                            sshHost = sshHost.trim(),
                            sshPort = port,
                            sshUser = sshUser.trim(),
                            sshPassword = sshPassword,
                            sshPrivateKey = sshPrivateKey.trim()
                        )
                    )
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(skipLabel ?: "Cancel")
            }
        }
    )
}
