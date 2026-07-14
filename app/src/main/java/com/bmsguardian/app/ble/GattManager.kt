package com.bmsguardian.app.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import android.util.Log
import com.bmsguardian.app.BuildConfig
import com.bmsguardian.app.util.BmsDeviceFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * GattManager — manages the BLE GATT connection lifecycle.
 *
 * This class performs NO write operations to any BMS device.
 * Its sole purpose is to hold the GATT connection slot open (channel lock)
 * and classify the connected device type from service UUIDs alone.
 *
 * Write operations were explicitly removed to prevent any risk of
 * unauthorised interaction with BMS hardware.
 */
@SuppressLint("MissingPermission")
class GattManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onConnectionStateChanged: (state: ConnectionState) -> Unit,
    private val onDeviceConnected: (name: String?, mac: String?) -> Unit,
    private val onAttackDetected: () -> Unit,
    private val onManufacturerDetected: (manufacturer: BmsDeviceFilter.BmsManufacturer) -> Unit
) {

    enum class ConnectionState {
        DISCONNECTED, CONNECTING, CONNECTED, RECONNECTING
    }

    private var gatt: BluetoothGatt? = null
    private var targetDevice: BluetoothDevice? = null
    private var keepAliveJob: Job? = null
    private var reconnectJob: Job? = null
    private var attackClearJob: Job? = null

    // ── Timeout jobs ─────────────────────────────────────────────────────────
    private var connectTimeoutJob: Job? = null
    private var serviceDiscoveryTimeoutJob: Job? = null

    private var currentState = ConnectionState.DISCONNECTED

    private val gattCallback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    cancelConnectTimeout()

                    if (BuildConfig.DEBUG) Log.d(TAG, "Connected to ${gatt.device.address}")
                    currentState = ConnectionState.CONNECTED
                    onConnectionStateChanged(ConnectionState.CONNECTED)

                    try {
                        val name = gatt.device.name
                        val mac = gatt.device.address
                        onDeviceConnected(name, mac)
                    } catch (e: SecurityException) {
                        Log.e(TAG, "Cannot read device name: ${e.message}")
                        onDeviceConnected(null, gatt.device.address)
                    }

                    try {
                        gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
                        gatt.discoverServices()
                        startServiceDiscoveryTimeout()
                    } catch (e: SecurityException) {
                        Log.e(TAG, "SecurityException after connect: ${e.message}")
                        triggerDisconnectAndRestart()
                    }

                    startKeepAlive()
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (BuildConfig.DEBUG) Log.w(TAG, "Disconnected status=$status")
                    cancelAllTimeouts()
                    stopKeepAlive()
                    closeGatt()

                    currentState = ConnectionState.RECONNECTING
                    onConnectionStateChanged(ConnectionState.RECONNECTING)

                    reconnectJob?.cancel()
                    reconnectJob = scope.launch(Dispatchers.IO) {
                        reconnectImmediately()
                    }
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            cancelServiceDiscoveryTimeout()

            if (status != BluetoothGatt.GATT_SUCCESS) {
                Log.e(TAG, "Service discovery failed with status=$status")
                triggerDisconnectAndRestart()
                return
            }

            val serviceUuids = gatt.services?.map { it.uuid } ?: emptyList()

            // Classify purely from service UUIDs — no writes performed.
            classifyAndReport(gatt, serviceUuids)

            enableAttackMonitoring(gatt)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "Characteristic changed on ${characteristic.uuid} — possible attack")
            } else {
                Log.w(TAG, "Unexpected BLE notification received")
            }
            onAttackDetected()
            scheduleAttackClear()
        }

        @Deprecated("Used for API < 33")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "Characteristic changed (legacy) on ${characteristic.uuid} — possible attack")
            } else {
                Log.w(TAG, "Unexpected BLE notification received (legacy)")
            }
            onAttackDetected()
            scheduleAttackClear()
        }
    }

    fun connect(device: BluetoothDevice) {
        targetDevice = device
        currentState = ConnectionState.CONNECTING
        onConnectionStateChanged(ConnectionState.CONNECTING)
        connectToDevice(device)
        startConnectTimeout()
    }

    private fun connectToDevice(device: BluetoothDevice) {
        closeGatt()
        try {
            gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            } else {
                device.connectGatt(context, false, gattCallback)
            }
            if (BuildConfig.DEBUG) Log.d(TAG, "connectGatt called")
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException on connectGatt: ${e.message}")
            currentState = ConnectionState.DISCONNECTED
            onConnectionStateChanged(ConnectionState.DISCONNECTED)
        }
    }

    private suspend fun reconnectImmediately() {
        val device = targetDevice ?: return
        var attempt = 0
        while (currentState == ConnectionState.RECONNECTING) {
            attempt++
            if (BuildConfig.DEBUG) Log.d(TAG, "Reconnect attempt #$attempt")
            scope.launch(Dispatchers.Main) {
                startConnectTimeout()
                connectToDevice(device)
            }
            delay(3000)
            if (attempt >= 3) delay(7000)
        }
    }

    /**
     * Classify the connected device from its advertised service UUIDs and name.
     * No authentication frames or write operations are involved.
     */
    private fun classifyAndReport(gatt: BluetoothGatt, serviceUuids: List<java.util.UUID>) {
        val deviceName = try { gatt.device.name } catch (e: SecurityException) { null }
        val manufacturer = BmsDeviceFilter.classifyManufacturer(
            serviceUuids = serviceUuids,
            deviceName = deviceName
        )
        if (BuildConfig.DEBUG) Log.d(TAG, "Manufacturer classified as: $manufacturer")
        onManufacturerDetected(manufacturer)
    }

    private fun enableAttackMonitoring(gatt: BluetoothGatt) {
        listOf(
            BmsDeviceFilter.UUID_CHAR_FFE1,
            BmsDeviceFilter.UUID_CHAR_FF01,
            BmsDeviceFilter.UUID_CHAR_FFF1
        ).forEach { uuid ->
            gatt.services?.forEach { service ->
                service.getCharacteristic(uuid)?.let { char ->
                    try {
                        gatt.setCharacteristicNotification(char, true)
                    } catch (e: SecurityException) {
                        Log.e(TAG, "Notification enable failed: ${e.message}")
                    }
                }
            }
        }
    }

    private fun scheduleAttackClear() {
        attackClearJob?.cancel()
        attackClearJob = scope.launch {
            delay(30_000)
            if (currentState == ConnectionState.CONNECTED) {
                com.bmsguardian.app.state.GuardianState.clearAttack()
            }
        }
    }

    private fun startKeepAlive() {
        keepAliveJob?.cancel()
        keepAliveJob = scope.launch(Dispatchers.IO) {
            while (true) {
                delay(30_000)
                val currentGatt = gatt
                if (currentGatt == null) break
                try {
                    currentGatt.discoverServices()
                } catch (e: SecurityException) {
                    Log.e(TAG, "Keep-alive failed — permission revoked: ${e.message}")
                    scope.launch(Dispatchers.Main) { triggerDisconnectAndRestart() }
                    break
                }
            }
        }
    }

    private fun stopKeepAlive() {
        keepAliveJob?.cancel()
        keepAliveJob = null
        attackClearJob?.cancel()
        attackClearJob = null
    }

    private fun closeGatt() {
        try {
            gatt?.close()
        } catch (e: SecurityException) {
            Log.e(TAG, "gatt.close() failed: ${e.message}")
        } finally {
            gatt = null
        }
    }

    // ── Timeout helpers ───────────────────────────────────────────────────────

    private fun startConnectTimeout() {
        connectTimeoutJob?.cancel()
        connectTimeoutJob = scope.launch {
            delay(CONNECT_TIMEOUT_MS)
            if (currentState == ConnectionState.CONNECTING ||
                currentState == ConnectionState.RECONNECTING) {
                Log.w(TAG, "Connect timeout — retrying")
                closeGatt()
                val device = targetDevice
                if (device != null && currentState == ConnectionState.CONNECTING) {
                    currentState = ConnectionState.RECONNECTING
                    onConnectionStateChanged(ConnectionState.RECONNECTING)
                    reconnectJob?.cancel()
                    reconnectJob = scope.launch(Dispatchers.IO) { reconnectImmediately() }
                }
            }
        }
    }

    private fun cancelConnectTimeout() {
        connectTimeoutJob?.cancel()
        connectTimeoutJob = null
    }

    private fun startServiceDiscoveryTimeout() {
        serviceDiscoveryTimeoutJob?.cancel()
        serviceDiscoveryTimeoutJob = scope.launch {
            delay(SERVICE_DISCOVERY_TIMEOUT_MS)
            if (currentState == ConnectionState.CONNECTED) {
                Log.w(TAG, "Service discovery timeout — reconnecting")
                triggerDisconnectAndRestart()
            }
        }
    }

    private fun cancelServiceDiscoveryTimeout() {
        serviceDiscoveryTimeoutJob?.cancel()
        serviceDiscoveryTimeoutJob = null
    }

    private fun cancelAllTimeouts() {
        cancelConnectTimeout()
        cancelServiceDiscoveryTimeout()
    }

    private fun triggerDisconnectAndRestart() {
        cancelAllTimeouts()
        stopKeepAlive()
        try {
            gatt?.disconnect()
        } catch (e: SecurityException) {
            Log.e(TAG, "triggerDisconnectAndRestart disconnect failed: ${e.message}")
            closeGatt()
            currentState = ConnectionState.DISCONNECTED
            onConnectionStateChanged(ConnectionState.DISCONNECTED)
        }
    }

    fun disconnect() {
        reconnectJob?.cancel()
        reconnectJob = null
        cancelAllTimeouts()
        stopKeepAlive()
        try {
            gatt?.disconnect()
        } catch (e: SecurityException) {
            Log.e(TAG, "disconnect() failed: ${e.message}")
        }
        closeGatt()
        targetDevice = null
        currentState = ConnectionState.DISCONNECTED
        onConnectionStateChanged(ConnectionState.DISCONNECTED)
    }

    companion object {
        private const val TAG = "GattManager"
        private const val CONNECT_TIMEOUT_MS = 15_000L
        private const val SERVICE_DISCOVERY_TIMEOUT_MS = 10_000L
    }
}