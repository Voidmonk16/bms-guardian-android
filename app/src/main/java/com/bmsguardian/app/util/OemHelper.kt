package com.bmsguardian.app.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log

/**
 * OemHelper — detects device manufacturer and provides deep-link intents
 * to the correct battery optimization settings screen.
 * There is no programmatic fix for OEM kill switches — user must act manually.
 */
object OemHelper {

    enum class OemType {
        SAMSUNG, XIAOMI, REALME, OPPO, HUAWEI, ONEPLUS, VIVO, STOCK
    }

    data class OemSetupStep(
        val instruction: String,
        val intent: Intent?
    )

    fun detectOem(): OemType {
        val manufacturer = Build.MANUFACTURER.uppercase()
        return when {
            manufacturer.contains("SAMSUNG") -> OemType.SAMSUNG
            manufacturer.contains("XIAOMI") || manufacturer.contains("REDMI") -> OemType.XIAOMI
            manufacturer.contains("REALME") -> OemType.REALME
            manufacturer.contains("OPPO") -> OemType.OPPO
            manufacturer.contains("HUAWEI") || manufacturer.contains("HONOR") -> OemType.HUAWEI
            manufacturer.contains("ONEPLUS") -> OemType.ONEPLUS
            manufacturer.contains("VIVO") -> OemType.VIVO
            else -> OemType.STOCK
        }
    }

    fun getSetupSteps(context: Context): List<OemSetupStep> {
        return when (detectOem()) {
            OemType.SAMSUNG -> listOf(
                OemSetupStep(
                    "Open Battery settings and find 'Background usage limits'",
                    getLaunchIntent("com.samsung.android.lool")
                        ?: getSettingsIntent("com.samsung.android.sm.battery")
                ),
                OemSetupStep(
                    "Tap 'Never sleeping apps' and add BMS Guardian",
                    null
                )
            )

            OemType.XIAOMI -> listOf(
                OemSetupStep(
                    "Open Security app → Battery → App battery saver",
                    getLaunchIntent("com.miui.securitycenter")
                ),
                OemSetupStep(
                    "Find BMS Guardian and set to 'No restrictions'",
                    null
                ),
                OemSetupStep(
                    "Also enable Auto-start for BMS Guardian in Security → Permissions",
                    null
                )
            )

            OemType.REALME, OemType.OPPO -> listOf(
                OemSetupStep(
                    "Open Phone Manager → Privacy Permissions → Startup Manager",
                    getLaunchIntent("com.coloros.safecenter")
                        ?: getLaunchIntent("com.oppo.safe")
                ),
                OemSetupStep(
                    "Enable BMS Guardian in the startup manager list",
                    null
                ),
                OemSetupStep(
                    "Also go to Settings → Battery → turn off 'Abnormal apps' detection",
                    null
                )
            )

            OemType.HUAWEI -> listOf(
                OemSetupStep(
                    "Open Phone Manager → App launch",
                    getLaunchIntent("com.huawei.systemmanager")
                ),
                OemSetupStep(
                    "Find BMS Guardian, disable Auto-manage, and enable all three toggles: Auto-launch, Secondary launch, Run in background",
                    null
                )
            )

            OemType.ONEPLUS -> listOf(
                OemSetupStep(
                    "Go to Settings → Battery → Battery Optimisation",
                    getSettingsIntent("android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS")
                ),
                OemSetupStep(
                    "Find BMS Guardian and select 'Don't optimise'",
                    null
                )
            )

            OemType.VIVO -> listOf(
                OemSetupStep(
                    "Open iManager → App Manager → Auto-start Manager",
                    getLaunchIntent("com.vivo.permissionmanager")
                ),
                OemSetupStep(
                    "Enable BMS Guardian in auto-start list",
                    null
                )
            )

            OemType.STOCK -> listOf(
                OemSetupStep(
                    "Go to Settings → Apps → BMS Guardian → Battery → Unrestricted",
                    getSettingsIntent("android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS")
                )
            )
        }
    }

    fun getOemDisplayName(): String {
        return when (detectOem()) {
            OemType.SAMSUNG -> "Samsung"
            OemType.XIAOMI -> "Xiaomi / MIUI"
            OemType.REALME -> "Realme"
            OemType.OPPO -> "Oppo"
            OemType.HUAWEI -> "Huawei"
            OemType.ONEPLUS -> "OnePlus"
            OemType.VIVO -> "Vivo"
            OemType.STOCK -> "Android"
        }
    }

    private fun getLaunchIntent(packageName: String): Intent? {
        return try {
            Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                setPackage(packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } catch (e: Exception) {
            Log.w("OemHelper", "Package not found: $packageName")
            null
        }
    }

    private fun getSettingsIntent(action: String): Intent {
        return Intent(action).apply {
            data = Uri.parse("package:com.bmsguardian.app")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}