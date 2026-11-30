package com.umdahtech.antigravityremote.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.umdahtech.antigravityremote.domain.PcProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class SecureProfileStore(context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        EncryptedSharedPreferences.create(
            context.applicationContext,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private val _profiles = MutableStateFlow<List<PcProfile>>(emptyList())
    val profiles: StateFlow<List<PcProfile>> = _profiles.asStateFlow()

    init {
        _profiles.value = loadFromPrefs()
    }

    fun getProfile(id: String): PcProfile? = _profiles.value.firstOrNull { it.id == id }

    fun saveOrUpdate(profile: PcProfile): PcProfile {
        val current = _profiles.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.id == profile.id }
        val updated = profile.copy(lastConnectedAt = System.currentTimeMillis())

        if (existingIdx >= 0) {
            current[existingIdx] = updated
        } else {
            // If a profile with the exact same pairId, sshHost or baseUrl exists, update its credentials
            val matchIdx = current.indexOfFirst {
                (profile.pairId.isNotBlank() && it.pairId == profile.pairId) ||
                    (profile.sshHost.isNotBlank() && it.sshHost == profile.sshHost) ||
                    (profile.baseUrl.isNotBlank() && it.baseUrl == profile.baseUrl)
            }
            if (matchIdx >= 0) {
                val prev = current[matchIdx]
                val resolvedName = if (prev.isCustomName) {
                    prev.name
                } else {
                    profile.name.ifBlank { prev.name }
                }
                val merged = prev.copy(
                    name = resolvedName,
                    isCustomName = prev.isCustomName || profile.isCustomName,
                    baseUrl = profile.baseUrl.ifBlank { prev.baseUrl },
                    apiKey = profile.apiKey.ifBlank { prev.apiKey },
                    pairId = profile.pairId.ifBlank { prev.pairId },
                    sharedSecret = profile.sharedSecret.ifBlank { prev.sharedSecret },
                    sshHost = profile.sshHost.ifBlank { prev.sshHost },
                    sshPort = if (profile.sshHost.isNotBlank()) profile.sshPort else prev.sshPort,
                    sshUser = profile.sshUser.ifBlank { prev.sshUser },
                    sshPassword = profile.sshPassword.ifBlank { prev.sshPassword },
                    sshPrivateKey = profile.sshPrivateKey.ifBlank { prev.sshPrivateKey },
                    lastConnectedAt = System.currentTimeMillis()
                )
                current[matchIdx] = merged
                persist(current)
                return merged
            } else {
                current.add(0, updated)
            }
        }

        persist(current)
        return updated
    }

    fun updateTunnelCredentials(profileId: String, newBaseUrl: String, newApiKey: String?): PcProfile? {
        val current = _profiles.value.toMutableList()
        val idx = current.indexOfFirst { it.id == profileId }
        if (idx < 0) return null

        val prev = current[idx]
        val updated = prev.copy(
            baseUrl = newBaseUrl.trim().trimEnd('/'),
            apiKey = newApiKey?.takeIf { it.isNotBlank() } ?: prev.apiKey,
            lastConnectedAt = System.currentTimeMillis()
        )
        current[idx] = updated
        persist(current)
        return updated
    }

    fun renameProfile(profileId: String, newName: String): PcProfile? {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return null
        val current = _profiles.value.toMutableList()
        val idx = current.indexOfFirst { it.id == profileId }
        if (idx < 0) return null

        val updated = current[idx].copy(
            name = trimmed,
            isCustomName = true
        )
        current[idx] = updated
        persist(current)
        return updated
    }

    fun delete(profileId: String) {
        val current = _profiles.value.filterNot { it.id == profileId }
        persist(current)
    }

    private fun persist(list: List<PcProfile>) {
        val sorted = list.sortedByDescending { it.lastConnectedAt }
        val encoded = json.encodeToString(sorted)
        prefs.edit().putString(KEY_PROFILES, encoded).apply()
        _profiles.value = sorted
    }

    private fun loadFromPrefs(): List<PcProfile> {
        val raw = prefs.getString(KEY_PROFILES, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<PcProfile>>(raw)
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "antigravity_remote_secure_profiles"
        private const val KEY_PROFILES = "pc_profiles_json"
    }
}
