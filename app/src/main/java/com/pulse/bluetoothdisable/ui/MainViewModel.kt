package com.pulse.bluetoothdisable.ui

import com.pulse.bluetoothdisable.policy.Restriction
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pulse.bluetoothdisable.admin.DeviceOwnerManager
import com.pulse.bluetoothdisable.diagnostics.CapabilityDetector
import com.pulse.bluetoothdisable.domain.ProtectionEngine
import com.pulse.bluetoothdisable.domain.ProtectionError
import com.pulse.bluetoothdisable.domain.ProtectionResult
import com.pulse.bluetoothdisable.domain.ProtectionState
import com.pulse.bluetoothdisable.policy.AndroidBluetoothPolicyController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class ProtectionUiState(
    val state: ProtectionState = ProtectionState.NOT_PROVISIONED,
    val error: ProtectionError? = null,
    // Ownership is independent of Bluetooth capability and policy-read errors.
    val isDeviceOwner: Boolean = false,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val deviceOwnerStatus = DeviceOwnerManager(application)
    private val engine = ProtectionEngine(
        deviceOwnerStatus = deviceOwnerStatus,
        bluetoothCapability = CapabilityDetector(application),
        bluetoothPolicy = AndroidBluetoothPolicyController(application),
    )

    private val _uiState = MutableStateFlow(ProtectionUiState())
    val uiState: StateFlow<ProtectionUiState> = _uiState.asStateFlow()

    private val operationMutex = Mutex()
    private var operationJob: Job? = null

    private val restrictions = com.pulse.bluetoothdisable.policy.DeviceRestrictions(application)
    private val _cards = MutableStateFlow<Map<Restriction, ProtectionUiState>>(emptyMap())
    val cards = _cards.asStateFlow()
    private val cardJobs = mutableMapOf<Restriction, Job>()

    init {
        refresh()
    }

    fun changeCard(kind: Restriction, block: Boolean?) {
        if (kind !in Restriction.additional || !_uiState.value.isDeviceOwner) return
        if (block == null && cardJobs[kind]?.isActive == true) return
        val current = _cards.value[kind]?.state
        if (block == true && current != ProtectionState.READY) return
        if (block == false && current != ProtectionState.PROTECTED) return
        // A refresh must not swallow a tap on an enabled switch. The state
        // checks above already reject taps while a write is in progress.
        cardJobs[kind]?.cancel()
        cardJobs[kind] = viewModelScope.launch {
            if (block != null) {
                val transition = if (block) ProtectionState.ENABLING else ProtectionState.DISABLING
                _cards.value += kind to ProtectionUiState(transition)
            }
            val result = withContext(Dispatchers.IO) { restrictions.applyOrRead(kind, block) }
            if (_uiState.value.isDeviceOwner) _cards.value += kind to result
        }
    }

    fun refresh() {
        launchEngineOperation(engine::currentState)
    }

    fun enableProtection() {
        _uiState.value = _uiState.value.copy(state = ProtectionState.ENABLING, error = null)
        launchEngineOperation(engine::enableProtection)
    }

    fun disableProtection() {
        _uiState.value = _uiState.value.copy(state = ProtectionState.DISABLING, error = null)
        launchEngineOperation(engine::disableProtection)
    }

    private fun launchEngineOperation(operation: () -> ProtectionResult) {
        // DevicePolicyManager and Bluetooth adapter calls are system-service work and must not
        // block Compose's main/UI thread. The mutex also prevents a cancelled but already-running
        // platform call from racing a newer request. Only the newest coroutine may publish UI state.
        operationJob?.cancel()
        operationJob = viewModelScope.launch {
            val (result, isDeviceOwner) = withContext(Dispatchers.IO) {
                operationMutex.withLock {
                    operation() to deviceOwnerStatus.isDeviceOwner()
                }
            }
            applyResult(result, isDeviceOwner)
            if (isDeviceOwner) Restriction.additional.forEach { changeCard(it, null) }
        }
    }

    private fun applyResult(result: ProtectionResult, isDeviceOwner: Boolean) {
        if (!isDeviceOwner) _cards.value = emptyMap()
        _uiState.value = when (result) {
            is ProtectionResult.Success -> ProtectionUiState(
                state = result.state,
                isDeviceOwner = isDeviceOwner,
            )
            is ProtectionResult.Failure -> ProtectionUiState(
                state = ProtectionState.ERROR,
                error = result.error,
                isDeviceOwner = isDeviceOwner,
            )
        }
    }
}
