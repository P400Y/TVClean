package com.tvclean.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tvclean.app.adb.DiscoveredTvService
import com.tvclean.app.adb.NsdDiscoveryManager
import com.tvclean.app.data.AdPrivacyStatus
import com.tvclean.app.data.ConnectedTvInfo
import com.tvclean.app.data.DiskStatsEntry
import com.tvclean.app.data.DisplayLauncherStatus
import com.tvclean.app.data.MemoryDiagnostics
import com.tvclean.app.data.OperationLogEntity
import com.tvclean.app.data.SavedTvEntity
import com.tvclean.app.data.SecureCredentialStore
import com.tvclean.app.data.TvCleanDatabase
import com.tvclean.app.data.TvCleanRepository
import com.tvclean.core.adb.ClassifiedPackage
import com.tvclean.core.adb.CommandValidator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PendingCommandConfirmation(
    val title: String,
    val category: String,
    val summary: String,
    val command: CommandValidator.ValidatedCommand,
    val isDestructive: Boolean = false,
    val onCompleted: (() -> Unit)? = null
)

class TvCleanViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = TvCleanRepository(
        credentialStore = SecureCredentialStore(application),
        database = TvCleanDatabase.getInstance(application)
    )
    private val discoveryManager = NsdDiscoveryManager(application)

    val connectedTv: StateFlow<ConnectedTvInfo?> = repository.connectedTv
    val savedTvs: StateFlow<List<SavedTvEntity>> = repository.savedTvs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val operationLogs: StateFlow<List<OperationLogEntity>> = repository.operationLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _discoveredServices = MutableStateFlow<List<DiscoveredTvService>>(emptyList())
    val discoveredServices: StateFlow<List<DiscoveredTvService>> = _discoveredServices.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _feedback = MutableStateFlow<Pair<String, Boolean>?>(null)
    val feedback: StateFlow<Pair<String, Boolean>?> = _feedback.asStateFlow()

    private val _packages = MutableStateFlow<List<ClassifiedPackage>>(emptyList())
    val packages: StateFlow<List<ClassifiedPackage>> = _packages.asStateFlow()

    private val _diskStats = MutableStateFlow<List<DiskStatsEntry>>(emptyList())
    val diskStats: StateFlow<List<DiskStatsEntry>> = _diskStats.asStateFlow()

    private val _adStatus = MutableStateFlow<AdPrivacyStatus?>(null)
    val adStatus: StateFlow<AdPrivacyStatus?> = _adStatus.asStateFlow()

    private val _memoryDiagnostics = MutableStateFlow<MemoryDiagnostics?>(null)
    val memoryDiagnostics: StateFlow<MemoryDiagnostics?> = _memoryDiagnostics.asStateFlow()

    private val _displayStatus = MutableStateFlow<DisplayLauncherStatus?>(null)
    val displayStatus: StateFlow<DisplayLauncherStatus?> = _displayStatus.asStateFlow()

    private val _permissionInspection = MutableStateFlow<Pair<String, List<String>>?>(null)
    val permissionInspection: StateFlow<Pair<String, List<String>>?> = _permissionInspection.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingCommandConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingCommandConfirmation?> = _pendingConfirmation.asStateFlow()

    init {
        startDiscovery()
    }

    private fun startDiscovery() {
        viewModelScope.launch {
            discoveryManager.discoverServices(pairing = false).collect { service ->
                val current = _discoveredServices.value.toMutableList()
                current.removeAll { it.host == service.host && it.port == service.port }
                current.add(service)
                _discoveredServices.value = current
            }
        }
        viewModelScope.launch {
            discoveryManager.discoverServices(pairing = true).collect { service ->
                val current = _discoveredServices.value.toMutableList()
                current.removeAll { it.host == service.host && it.port == service.port }
                current.add(service)
                _discoveredServices.value = current
            }
        }
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    fun pairAndConnect(
        host: String,
        pairingPort: Int?,
        pairingCode: String,
        connectPort: Int,
        onConnected: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            if (pairingPort != null && pairingCode.isNotBlank()) {
                val pairRes = repository.pairTv(host, pairingPort, pairingCode)
                if (pairRes.isFailure) {
                    _feedback.value = (pairRes.exceptionOrNull()?.message ?: "Pairing failed") to true
                    _isBusy.value = false
                    return@launch
                }
            }
            val connRes = repository.connectTv(host, connectPort)
            _isBusy.value = false
            if (connRes.isSuccess) {
                onConnected()
            } else {
                _feedback.value = (connRes.exceptionOrNull()?.message ?: "Connection failed") to true
            }
        }
    }

    fun disconnect() {
        repository.disconnect()
        _packages.value = emptyList()
        _diskStats.value = emptyList()
        _adStatus.value = null
        _memoryDiagnostics.value = null
        _displayStatus.value = null
    }

    fun refreshPackages() = launchAction {
        repository.scanPackages().onSuccess { _packages.value = it }
            .onFailure { _feedback.value = (it.message ?: "Unable to scan packages") to true }
    }

    fun refreshDiskStats() = launchAction {
        connectedTv.value?.let { repository.refreshDeviceInfo(it.host, it.port) }
        repository.scanDiskStats().onSuccess { _diskStats.value = it }
            .onFailure { _feedback.value = (it.message ?: "Unable to read storage stats") to true }
    }

    fun refreshAdStatus() = launchAction {
        repository.fetchAdPrivacyStatus().onSuccess { _adStatus.value = it }
            .onFailure { _feedback.value = (it.message ?: "Unable to read ad settings") to true }
    }

    fun refreshPerformance() = launchAction {
        connectedTv.value?.let { repository.refreshDeviceInfo(it.host, it.port) }
        repository.fetchMemoryDiagnostics().onSuccess { _memoryDiagnostics.value = it }
            .onFailure { _feedback.value = (it.message ?: "Unable to read diagnostics") to true }
    }

    fun refreshDisplayLauncher() = launchAction {
        repository.fetchDisplayLauncherStatus().onSuccess { _displayStatus.value = it }
            .onFailure { _feedback.value = (it.message ?: "Unable to read display settings") to true }
    }

    fun inspectPermissions(packageName: String) = launchAction {
        val cmd = CommandValidator.getPackagePermissions(packageName)
            .getOrElse {
                _feedback.value = (it.message ?: "Invalid package") to true
                return@launchAction
            }
        repository.executeConfirmedCommand("PRIVACY", "Inspect permissions for $packageName", cmd)
            .onSuccess { raw ->
                _permissionInspection.value = packageName to raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
            }
            .onFailure { _feedback.value = (it.message ?: "Permission scan failed") to true }
    }

    fun requestConfirmation(confirmation: PendingCommandConfirmation) {
        _pendingConfirmation.value = confirmation
    }

    fun dismissConfirmation() {
        _pendingConfirmation.value = null
    }

    fun executePendingConfirmation() {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        launchAction {
            val res = repository.executeConfirmedCommand(
                category = pending.category,
                summary = pending.summary,
                command = pending.command
            )
            if (res.isSuccess) {
                _feedback.value = "${pending.summary} completed." to false
                pending.onCompleted?.invoke()
            } else {
                _feedback.value = (res.exceptionOrNull()?.message ?: "Operation failed") to true
            }
        }
    }

    private fun launchAction(block: suspend () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            block()
            _isBusy.value = false
        }
    }
}
