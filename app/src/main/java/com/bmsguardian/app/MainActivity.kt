package com.bmsguardian.app

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.bmsguardian.app.service.BmsGuardianService
import com.bmsguardian.app.state.GuardianState
import com.bmsguardian.app.ui.HomeScreen
import com.bmsguardian.app.ui.theme.BMSGuardianTheme

class MainActivity : ComponentActivity() {

    private var bluetoothAdapter: BluetoothAdapter? = null
    private var bluetoothEnabled by mutableStateOf(false)
    private var selectedLanguage by mutableStateOf("en")

    private val bluetoothStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                bluetoothEnabled = state == BluetoothAdapter.STATE_ON
            }
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.values.all { it }) startGuardianService()
    }

    private val enableBluetoothLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        bluetoothEnabled = bluetoothAdapter?.isEnabled == true
        if (bluetoothEnabled) checkPermissionsAndStart()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val bluetoothManager = getSystemService(BluetoothManager::class.java)
        bluetoothAdapter = bluetoothManager?.adapter
        bluetoothEnabled = bluetoothAdapter?.isEnabled == true

        registerReceiver(
            bluetoothStateReceiver,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        )

        setContent {
            BMSGuardianTheme {
                val connectionState by GuardianState.connectionState.collectAsState()
                val connectedDeviceName by GuardianState.connectedDeviceName.collectAsState()
                val connectedDeviceMac by GuardianState.connectedDeviceMac.collectAsState()
                val attackDetected by GuardianState.attackDetected.collectAsState()
                val isMultiConnectionModule by GuardianState.isMultiConnectionModule.collectAsState()
                val detectedManufacturer by GuardianState.detectedManufacturer.collectAsState()
                val connectionTimestamp by GuardianState.connectionTimestamp.collectAsState()

                HomeScreen(
                    connectionState = connectionState,
                    connectedDeviceName = connectedDeviceName,
                    connectedDeviceMac = connectedDeviceMac,
                    attackDetected = attackDetected,
                    bluetoothEnabled = bluetoothEnabled,
                    isMultiConnectionModule = isMultiConnectionModule,
                    selectedLanguage = selectedLanguage,
                    detectedManufacturer = detectedManufacturer,
                    connectionTimestamp = connectionTimestamp,
                    onLanguageSelected = { selectedLanguage = it },
                    onStartProtection = { handleStartPressed() },
                    onStopProtection = { stopGuardianService() },
                    onSetupBatteryOptimization = { openBatteryOptimizationSettings() }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(bluetoothStateReceiver)
    }

    private fun handleStartPressed() {
        if (!bluetoothEnabled) {
            enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        } else {
            checkPermissionsAndStart()
        }
    }

    private fun checkPermissionsAndStart() {
        val permissions = mutableListOf<String>()
        if (!hasPermission(Manifest.permission.BLUETOOTH_SCAN))
            permissions.add(Manifest.permission.BLUETOOTH_SCAN)
        if (!hasPermission(Manifest.permission.BLUETOOTH_CONNECT))
            permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (!hasPermission(Manifest.permission.POST_NOTIFICATIONS))
                permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (permissions.isEmpty()) startGuardianService()
        else permissionLauncher.launch(permissions.toTypedArray())
    }

    private fun startGuardianService() {
        val intent = Intent(this, BmsGuardianService::class.java).apply {
            action = BmsGuardianService.ACTION_START
        }
        startForegroundService(intent)
    }

    private fun stopGuardianService() {
        val intent = Intent(this, BmsGuardianService::class.java).apply {
            action = BmsGuardianService.ACTION_STOP
        }
        startService(intent)
    }

    private fun openBatteryOptimizationSettings() {
        val steps = com.bmsguardian.app.util.OemHelper.getSetupSteps(this)
        steps.firstOrNull { it.intent != null }?.intent?.let { intent ->
            try {
                startActivity(intent)
            } catch (e: Exception) {
                startActivity(Intent(android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS))
            }
        }
    }

    private fun hasPermission(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
}