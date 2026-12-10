package com.mantujewellers.billing.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mantujewellers.billing.core.PlatformBridge
import com.mantujewellers.billing.data.MantuRepository
import com.mantujewellers.billing.database.MantuDbGateway
import com.mantujewellers.billing.network.SupabaseApiClient
import com.mantujewellers.billing.security.CredentialStore
import com.mantujewellers.billing.sync.SyncCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    platform: PlatformBridge,
    repository: MantuRepository,
    db: MantuDbGateway,
    apiClient: SupabaseApiClient,
    credentialStore: CredentialStore,
    syncCoordinator: SyncCoordinator
) : ViewModel() {
    val controller = MantuAppController(
        scope = viewModelScope,
        platform = platform,
        repository = repository,
        db = db,
        apiClient = apiClient,
        credentialStore = credentialStore,
        syncCoordinator = syncCoordinator
    )
}
