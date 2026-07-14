package com.bmsguardian.app.receiver

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.bmsguardian.app.service.BmsGuardianService

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                if (hasBlePermissions(context)) {
                    Log.d(TAG, "Boot received — permissions granted, starting service")
                    startGuardianService(context)
                } else {
                    Log.d(TAG, "Boot received — BLE permissions not yet granted, skipping")
                }
            }
        }
    }

    private fun hasBlePermissions(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context, Manifest.permission.BLUETOOTH_SCAN
        ) == PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun startGuardianService(context: Context) {
        val serviceIntent = Intent(context, BmsGuardianService::class.java).apply {
            action = BmsGuardianService.ACTION_START
        }
        try {
            context.startForegroundService(serviceIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start service on boot: ${e.message}")
        }
    }

    companion object {
        private const val TAG = "BootReceiver"
    }
}