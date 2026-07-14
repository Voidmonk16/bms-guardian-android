package com.bmsguardian.app.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanResult
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.bmsguardian.app.BmsGuardianApp
import com.bmsguardian.app.BuildConfig
import com.bmsguardian.app.MainActivity
import com.bmsguardian.app.R
import com.bmsguardian.app.ble.BleScanner
import com.bmsguardian.app.ble.GattManager
import com.bmsguardian.app.state.GuardianState
import com.bmsguardian.app.util.BmsDeviceFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

@SuppressLint("MissingPermission")
class BmsGuardianService : Service() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)

    private var bleScanner: BleScanner? = null
    private var gattManager: GattManager? = null
    private var bluetoothAdapter: BluetoothAdapter? = null
    private var isStopping = false

    inner class LocalBinder : Binder() {
        fun getService(): BmsGuardianService = this@BmsGuardianService
    }

    private val binder = LocalBinder()

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        startBasicForeground()
        val bluetoothManager = getSystemService(BluetoothManager::class.java)
        bluetoothAdapter = bluetoothManager?.adapter
        initGattManager()
        initBleScanner()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startProtection()
            ACTION_STOP -> {
                isStopping = true
                GuardianState.reset()
                bleScanner?.stopScan()
                bleScanner?.clearConnectedDevice()
                gattManager?.disconnect()
                cancelAlertNotifications()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    private fun startBasicForeground() {
        val notification = buildNotification("BMS Guardian", "Starting...")
        startForeground(BmsGuardianApp.NOTIFICATION_ID, notification)
    }

    private fun upgradeToConnectedDeviceForeground() {
        val notification = buildNotification("BMS Guardian", "Scanning for BMS devices...")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    BmsGuardianApp.NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            } else {
                startForeground(BmsGuardianApp.NOTIFICATION_ID, notification)
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Cannot upgrade foreground type: ${e.message}")
        }
    }

    private fun startProtection() {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            Log.e(TAG, "Bluetooth not available or disabled")
            updateNotification("BMS Guardian", "Bluetooth is off — protection paused")
            return
        }
        GuardianState.updateConnectionState(GattManager.ConnectionState.CONNECTING)
        upgradeToConnectedDeviceForeground()
        bleScanner?.startScan()
    }

    private fun initGattManager() {
        gattManager = GattManager(
            context = this,
            scope = serviceScope,
            onConnectionStateChanged = { state ->
                GuardianState.updateConnectionState(state)
                when (state) {
                    GattManager.ConnectionState.CONNECTED -> {
                        updateNotification("🛡️ BMS Guardian", "Vehicle protected")
                        bleScanner?.stopScan()
                        try {
                            bleScanner?.startMultiConnectionMonitor()
                        } catch (e: SecurityException) {
                            Log.e(TAG, "Cannot start monitor: ${e.message}")
                        }
                    }
                    GattManager.ConnectionState.RECONNECTING -> {
                        GuardianState.updateConnectedDevice(null, null)
                        updateNotification("⚠️ BMS Guardian", "Connection lost — reconnecting...")
                    }
                    GattManager.ConnectionState.DISCONNECTED -> {
                        GuardianState.updateConnectedDevice(null, null)
                        if (!isStopping) {
                            updateNotification("BMS Guardian", "Scanning for BMS devices...")
                            bleScanner?.startScan()
                        }
                    }
                    GattManager.ConnectionState.CONNECTING -> {
                        updateNotification("BMS Guardian", "Connecting to BMS...")
                    }
                }
            },
            onDeviceConnected = { name, mac ->
                GuardianState.updateConnectedDevice(name, mac)
            },
            onAttackDetected = {
                Log.w(TAG, "ATTACK DETECTED")
                GuardianState.reportAttack()
                updateNotification("🚨 Attack Detected!", "Unexpected connection to your battery")
                sendAttackAlert()
            },
            onManufacturerDetected = { manufacturer ->
                if (BuildConfig.DEBUG) Log.d(TAG, "Manufacturer: $manufacturer")
                GuardianState.updateManufacturer(manufacturer)
                // Update persistent notification to reflect protection level
                val notifMessage = when (manufacturer) {
                    BmsDeviceFilter.BmsManufacturer.JBD ->
                        "🔒 Permanent protection available — open Xiaoxiang app to set password"
                    BmsDeviceFilter.BmsManufacturer.CHANNEL_LOCK_ONLY ->
                        "⚡ Channel lock active — keep app running at all times"
                    BmsDeviceFilter.BmsManufacturer.UNKNOWN ->
                        "🛡️ Vehicle protected"
                }
                updateNotification("🛡️ BMS Guardian", notifMessage)
            }
        )
    }

    private fun initBleScanner() {
        val adapter = bluetoothAdapter ?: return
        bleScanner = BleScanner(
            bluetoothAdapter = adapter,
            onDeviceFound = { result: ScanResult ->
                if (BuildConfig.DEBUG) Log.d(TAG, "BMS found — connecting")
                bleScanner?.stopScan()
                bleScanner?.connectedDeviceMac = result.device.address
                try {
                    gattManager?.connect(result.device)
                } catch (e: SecurityException) {
                    Log.e(TAG, "SecurityException connecting: ${e.message}")
                }
            },
            onScanFailed = { errorCode ->
                Log.e(TAG, "Scan failed: $errorCode")
                updateNotification("BMS Guardian", "Scan error ($errorCode) — retrying")
            },
            onMultiConnectionDetected = { _ ->
                Log.w(TAG, "Multi-connection module detected")
                GuardianState.reportMultiConnectionModule()
                updateNotification(
                    "⚠️ Partial Protection",
                    "Your BMS supports multiple connections. Hardware dongle recommended."
                )
                sendMultiConnectionAlert()
            }
        )
    }

    private fun sendMultiConnectionAlert() {
        val alertNotification = NotificationCompat.Builder(this, BmsGuardianApp.CHANNEL_ID)
            .setContentTitle("⚠️ Weak BMS Module Detected")
            .setContentText("Your battery module accepts multiple connections. An attacker may still be able to connect. Hardware dongle strongly recommended.")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        try {
            val nm = NotificationManagerCompat.from(this)
            nm.notify(MULTI_CONNECTION_NOTIFICATION_ID, alertNotification)
        } catch (e: SecurityException) {
            Log.e(TAG, "Cannot send multi-connection alert: ${e.message}")
        }
    }

    private fun updateNotification(title: String, message: String) {
        val notification = buildNotification(title, message)
        try {
            val nm = NotificationManagerCompat.from(this)
            nm.notify(BmsGuardianApp.NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            Log.e(TAG, "Cannot update notification: ${e.message}")
        }
    }

    private fun buildNotification(title: String, message: String): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, BmsGuardianService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, BmsGuardianApp.CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(message)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(pendingIntent)
            .addAction(0, "Stop", stopIntent)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private fun sendAttackAlert() {
        val alertNotification = NotificationCompat.Builder(this, BmsGuardianApp.CHANNEL_ID)
            .setContentTitle("🚨 Attack Detected!")
            .setContentText("An unexpected device tried to connect to your battery.")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        try {
            val nm = NotificationManagerCompat.from(this)
            nm.notify(ATTACK_NOTIFICATION_ID, alertNotification)
        } catch (e: SecurityException) {
            Log.e(TAG, "Cannot send attack alert: ${e.message}")
        }
    }

    private fun cancelAlertNotifications() {
        try {
            val nm = NotificationManagerCompat.from(this)
            nm.cancel(ATTACK_NOTIFICATION_ID)
            nm.cancel(MULTI_CONNECTION_NOTIFICATION_ID)
        } catch (e: SecurityException) {
            Log.e(TAG, "Cannot cancel notifications: ${e.message}")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        bleScanner?.stopScan()
        bleScanner?.clearConnectedDevice()
        gattManager?.disconnect()
        cancelAlertNotifications()
        serviceScope.cancel()
        GuardianState.reset()
        if (BuildConfig.DEBUG) Log.d(TAG, "Service destroyed")
    }

    companion object {
        private const val TAG = "BmsGuardianService"
        private const val ATTACK_NOTIFICATION_ID = 1002
        private const val MULTI_CONNECTION_NOTIFICATION_ID = 1003
        const val ACTION_START = "com.bmsguardian.app.ACTION_START"
        const val ACTION_STOP = "com.bmsguardian.app.ACTION_STOP"
    }
}