package com.umdahtech.antigravityremote.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.umdahtech.antigravityremote.data.SecureProfileStore
import com.umdahtech.antigravityremote.domain.PcLiveStatus
import com.umdahtech.antigravityremote.domain.PcProfile
import com.umdahtech.antigravityremote.network.NostrSignalingClient
import com.umdahtech.antigravityremote.network.RemoteApiClient
import com.umdahtech.antigravityremote.ssh.SshManager
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HomeViewModel(
    private val profileStore: SecureProfileStore,
    private val apiClient: RemoteApiClient,
    private val sshManager: SshManager
) : ViewModel() {

    private val nostrClient = NostrSignalingClient()
    val profiles: StateFlow<List<PcProfile>> = profileStore.profiles

    private val _statuses = MutableStateFlow<Map<String, PcLiveStatus>>(emptyMap())
    val statuses: StateFlow<Map<String, PcLiveStatus>> = _statuses.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    init {
        refreshAllStatuses()
    }

    fun refreshAllStatuses() {
        val currentProfiles = profiles.value
        if (currentProfiles.isEmpty()) return

        viewModelScope.launch {
            _isRefreshing.value = true
            currentProfiles.forEach { profile ->
                _statuses.update { it + (profile.id to (it[profile.id] ?: PcLiveStatus()).copy(checking = true)) }
            }

            coroutineScope {
                currentProfiles.map { profile ->
                    async {
                        var activeProfile = profile
                        var daemonOnline = false
                        var serverOnline = false

                        if (profile.hasNostrPairing) {
                            val discovered = nostrClient.discoverBestEndpoint(profile)
                            daemonOnline = discovered.daemonOnline
                            serverOnline = discovered.serverOnline
                            if (!discovered.bestUrl.isNullOrBlank() && discovered.bestUrl != profile.baseUrl) {
                                activeProfile = profileStore.updateTunnelCredentials(
                                    profileId = profile.id,
                                    newBaseUrl = discovered.bestUrl,
                                    newApiKey = null
                                ) ?: profile
                            }
                        } else if (profile.hasTunnelConfig) {
                            val daemonStatus = apiClient.getDaemonStatus(profile.baseUrl, profile.apiKey).getOrNull()
                            daemonOnline = daemonStatus?.ok == true
                            serverOnline = daemonStatus?.serverOnline == true
                        }

                        val health = if (activeProfile.hasTunnelConfig && (serverOnline || !daemonOnline)) {
                            apiClient.getHealth(activeProfile.baseUrl, activeProfile.apiKey).getOrNull()
                        } else {
                            null
                        }
                        if (health?.ok == true) {
                            daemonOnline = true
                            serverOnline = true
                        }

                        _statuses.update {
                            it + (
                                profile.id to PcLiveStatus(
                                    daemonOnline = daemonOnline,
                                    serverOnline = serverOnline,
                                    tunnelOnline = daemonOnline,
                                    cdpReachable = health?.cdpReachable == true || health?.cdp?.reachable == true,
                                    sshReachable = false,
                                    checking = false
                                )
                            )
                        }
                    }
                }.forEach { it.await() }
            }
            _isRefreshing.value = false
        }
    }

    fun saveProfile(profile: PcProfile): PcProfile {
        val saved = profileStore.saveOrUpdate(profile)
        refreshAllStatuses()
        return saved
    }

    fun renameProfile(profileId: String, newName: String) {
        profileStore.renameProfile(profileId, newName)
    }

    fun deleteProfile(profileId: String) {
        profileStore.delete(profileId)
        _statuses.update { it - profileId }
    }

    class Factory(
        private val profileStore: SecureProfileStore,
        private val apiClient: RemoteApiClient,
        private val sshManager: SshManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(profileStore, apiClient, sshManager) as T
        }
    }
}
