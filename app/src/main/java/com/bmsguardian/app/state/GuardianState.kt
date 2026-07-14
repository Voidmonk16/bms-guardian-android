package com.bmsguardian.app.state

import com.bmsguardian.app.ble.GattManager
import com.bmsguardian.app.util.BmsDeviceFilter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * GuardianState — singleton that bridges BmsGuardianService and MainActivity.
 * Service writes state, MainActivity observes it via StateFlow.
 * No broadcast overhead, no binding complexity, zero battery impact.
 */
object GuardianState {

    private val _connectionState = MutableStateFlow(GattManager.ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<GattManager.ConnectionState> = _connectionState.asStateFlow()

    private val _connectedDeviceName = MutableStateFlow<String?>(null)
    val connectedDeviceName: StateFlow<String?> = _connectedDeviceName.asStateFlow()

    private val _connectedDeviceMac = MutableStateFlow<String?>(null)
    val connectedDeviceMac: StateFlow<String?> = _connectedDeviceMac.asStateFlow()

    private val _attackDetected = MutableStateFlow(false)
    val attackDetected: StateFlow<Boolean> = _attackDetected.asStateFlow()

    /**
     * True if the connected BMS module supports multiple simultaneous connections.
     * These modules keep advertising even while connected — meaning channel lock
     * alone cannot block attackers. User is warned and advised to use hardware dongle.
     */
    private val _isMultiConnectionModule = MutableStateFlow(false)
    val isMultiConnectionModule: StateFlow<Boolean> = _isMultiConnectionModule.asStateFlow()

    /**
     * Manufacturer classification for the currently connected device.
     * Drives guidance card content in HomeScreen.
     * Null until a device is connected and classified.
     */
    private val _detectedManufacturer = MutableStateFlow<BmsDeviceFilter.BmsManufacturer?>(null)
    val detectedManufacturer: StateFlow<BmsDeviceFilter.BmsManufacturer?> = _detectedManufacturer.asStateFlow()

    /**
     * Epoch millisecond when the current GATT connection was established.
     * Null when not connected. Used to show connection duration on HomeScreen.
     */
    private val _connectionTimestamp = MutableStateFlow<Long?>(null)
    val connectionTimestamp: StateFlow<Long?> = _connectionTimestamp.asStateFlow()

    // ─── Write functions (called from BmsGuardianService / GattManager) ───────

    fun updateConnectionState(state: GattManager.ConnectionState) {
        _connectionState.value = state
        if (state == GattManager.ConnectionState.CONNECTED) {
            _connectionTimestamp.value = System.currentTimeMillis()
        } else if (state == GattManager.ConnectionState.DISCONNECTED ||
            state == GattManager.ConnectionState.RECONNECTING) {
            _connectionTimestamp.value = null
        }
    }

    fun updateConnectedDevice(name: String?, mac: String?) {
        _connectedDeviceName.value = name
        _connectedDeviceMac.value = mac
    }

    fun updateManufacturer(manufacturer: BmsDeviceFilter.BmsManufacturer) {
        _detectedManufacturer.value = manufacturer
    }

    fun reportAttack() {
        _attackDetected.value = true
    }

    fun clearAttack() {
        _attackDetected.value = false
    }

    fun reportMultiConnectionModule() {
        _isMultiConnectionModule.value = true
    }

    fun reset() {
        _connectionState.value = GattManager.ConnectionState.DISCONNECTED
        _connectedDeviceName.value = null
        _connectedDeviceMac.value = null
        _attackDetected.value = false
        _isMultiConnectionModule.value = false
        _detectedManufacturer.value = null
        _connectionTimestamp.value = null
    }
}