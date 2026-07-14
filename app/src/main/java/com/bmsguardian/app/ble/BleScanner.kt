package com.bmsguardian.app.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.util.Log
import com.bmsguardian.app.BuildConfig
import com.bmsguardian.app.util.BmsDeviceFilter

@SuppressLint("MissingPermission")
class BleScanner(
    private val bluetoothAdapter: BluetoothAdapter,
    private val onDeviceFound: (result: ScanResult) -> Unit,
    private val onScanFailed: (errorCode: Int) -> Unit,
    private val onMultiConnectionDetected: ((mac: String) -> Unit)? = null
) {

    
    private var isScanningForDevice = false
    private var isMonitoring = false

    
    var connectedDeviceMac: String? = null

    
    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handleScanResult(result, isMonitorCallback = false)
        }

        override fun onScanFailed(errorCode: Int) {
            Log.e(TAG, "BLE scan failed: $errorCode")
            isScanningForDevice = false
            
            onScanFailed(errorCode)
        }
    }

    private val monitorCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handleScanResult(result, isMonitorCallback = true)
        }

        override fun onScanFailed(errorCode: Int) {
            Log.e(TAG, "BLE monitor scan failed: $errorCode")
            isMonitoring = false
            
        }
    }

    private fun handleScanResult(result: ScanResult, isMonitorCallback: Boolean) {
        val name = result.device.name
        val mac = result.device.address
        val uuids = result.scanRecord?.serviceUuids

        val matchedByUuid = uuids?.any { parcelUuid ->
            BmsDeviceFilter.ALL_SERVICE_UUIDS.contains(parcelUuid)
        } ?: false

        val matchedByName = BmsDeviceFilter.isKnownBmsName(name)

        if (matchedByUuid || matchedByName) {
            
            if (BuildConfig.DEBUG) {
                if (mac == connectedDeviceMac) {
                    Log.w(TAG, "Multi-connection module: $mac still advertising while connected")
                } else {
                    Log.d(TAG, "BMS device found: name=$name mac=$mac")
                }
            }

            if (mac == connectedDeviceMac) {
                onMultiConnectionDetected?.invoke(mac)
                return
            }

            
            if (!isMonitorCallback) {
                onDeviceFound(result)
            }
        }
    }

    private val scanFilters: List<ScanFilter> = BmsDeviceFilter.ALL_SERVICE_UUIDS.map { parcelUuid ->
        ScanFilter.Builder()
            .setServiceUuid(parcelUuid)
            .build()
    }

    private val scanSettings: ScanSettings = ScanSettings.Builder()
        .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
        .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
        .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
        .setNumOfMatches(ScanSettings.MATCH_NUM_MAX_ADVERTISEMENT)
        .build()

    private val monitorSettings: ScanSettings = ScanSettings.Builder()
        .setScanMode(ScanSettings.SCAN_MODE_LOW_POWER)
        .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
        .build()

    fun startScan() {
        
        if (isScanningForDevice) return
        if (!bluetoothAdapter.isEnabled) {
            Log.e(TAG, "Bluetooth off — cannot scan")
            return
        }
        val leScanner = bluetoothAdapter.bluetoothLeScanner ?: return
        try {
            leScanner.startScan(emptyList(), scanSettings, scanCallback)
            isScanningForDevice = true
            Log.d(TAG, "BLE scan started")
        } catch (e: SecurityException) {
            Log.e(TAG, "BLUETOOTH_SCAN permission missing: ${e.message}")
            // FIX #3: Propagate so the service can surface the error in the UI.
            onScanFailed(ScanCallback.SCAN_FAILED_APPLICATION_REGISTRATION_FAILED)
        }
    }

    
    fun startMultiConnectionMonitor() {
        if (isMonitoring) return
        if (!bluetoothAdapter.isEnabled) return
        val leScanner = bluetoothAdapter.bluetoothLeScanner ?: return
        try {
            leScanner.startScan(emptyList(), monitorSettings, monitorCallback)
            isMonitoring = true
            if (BuildConfig.DEBUG) Log.d(TAG, "Multi-connection monitor started for $connectedDeviceMac")
        } catch (e: SecurityException) {
            Log.e(TAG, "Cannot start monitor: ${e.message}")
            // Monitor failure is not critical — the primary GATT connection is still active.
        }
    }

    fun stopScan() {
        val leScanner = bluetoothAdapter.bluetoothLeScanner
        
        if (isScanningForDevice) {
            try {
                leScanner?.stopScan(scanCallback)
                if (BuildConfig.DEBUG) Log.d(TAG, "BLE device scan stopped")
            } catch (e: SecurityException) {
                Log.e(TAG, "BLUETOOTH_SCAN permission missing on stop: ${e.message}")
            } finally {
                isScanningForDevice = false
            }
        }
        if (isMonitoring) {
            try {
                leScanner?.stopScan(monitorCallback)
                if (BuildConfig.DEBUG) Log.d(TAG, "BLE monitor stopped")
            } catch (e: SecurityException) {
                Log.e(TAG, "BLUETOOTH_SCAN permission missing on monitor stop: ${e.message}")
            } finally {
                isMonitoring = false
            }
        }
    }

    
    fun isScanning() = isScanningForDevice || isMonitoring

    fun clearConnectedDevice() {
        connectedDeviceMac = null
    }

    companion object {
        private const val TAG = "BleScanner"
    }
}