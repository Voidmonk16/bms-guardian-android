package com.bmsguardian.app.util

import android.os.ParcelUuid
import java.util.UUID

/**
 * BmsDeviceFilter — compile-time constants for all known vulnerable BMS devices.
 * This file contains NO logic beyond classification. Constants only.
 * Used by BleScanner for filtering and GattManager for connection handling.
 *
 * NOTE: This app performs ZERO write operations to any BMS device.
 * Classification is based entirely on advertised service UUIDs and device names
 * observed passively during connection — no authentication or probing is performed.
 */
object BmsDeviceFilter {

    // ─── SERVICE UUIDs ────────────────────────────────────────────────────────

    /** Standard UART-over-BLE profile — covers Daly legacy, Grenergy, Lossigy FFE0, Epoch, Generic HM-10 */
    val UUID_SERVICE_FFE0: UUID = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")

    /** JBD / Overkill Solar profile — also covers Lossigy JBD-variant */
    val UUID_SERVICE_FF00: UUID = UUID.fromString("0000ff00-0000-1000-8000-00805f9b34fb")

    /** Modern Daly active balance boards */
    val UUID_SERVICE_FFF0: UUID = UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb")

    /** Daly native high-current active balancer — 128-bit custom UUID, full filter required */
    val UUID_SERVICE_DALY_NATIVE: UUID = UUID.fromString("f000ffc0-0451-4000-6000-000000000000")

    // ParcelUuid wrappers for ScanFilter.Builder
    val PARCEL_UUID_FFE0 = ParcelUuid(UUID_SERVICE_FFE0)
    val PARCEL_UUID_FF00 = ParcelUuid(UUID_SERVICE_FF00)
    val PARCEL_UUID_FFF0 = ParcelUuid(UUID_SERVICE_FFF0)
    val PARCEL_UUID_DALY_NATIVE = ParcelUuid(UUID_SERVICE_DALY_NATIVE)

    /** All service UUIDs to scan for — used to build ScanFilter list */
    val ALL_SERVICE_UUIDS = listOf(
        PARCEL_UUID_FFE0,
        PARCEL_UUID_FF00,
        PARCEL_UUID_FFF0,
        PARCEL_UUID_DALY_NATIVE
    )

    // ─── CHARACTERISTIC UUIDs ─────────────────────────────────────────────────
    // Used only for enabling attack-detection notifications (read/notify only).
    // No writes are performed to any of these characteristics.

    val UUID_CHAR_FFE1: UUID = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb")
    val UUID_CHAR_FF01: UUID = UUID.fromString("0000ff01-0000-1000-8000-00805f9b34fb")
    val UUID_CHAR_FFF1: UUID = UUID.fromString("0000fff1-0000-1000-8000-00805f9b34fb")

    // ─── DEVICE NAME PREFIXES ─────────────────────────────────────────────────

    val KNOWN_NAME_PREFIXES = listOf(
        "DALY", "DL-", "DT-", "JHB-",  // Daly (all variants)
        "JBD-",                          // JBD / Overkill
        "BAT-BMS",                       // Grenergy
        "LOS",                           // Lossigy
        "BMS",                           // Generic HM-10
        "H"                              // Epoch Li-ion (HxxEBP format — broad prefix match)
    )

    fun isKnownBmsName(name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        return KNOWN_NAME_PREFIXES.any { prefix ->
            name.uppercase().startsWith(prefix.uppercase())
        }
    }

    // ─── MANUFACTURER CLASSIFICATION ─────────────────────────────────────────

    /**
     * Manufacturer types with distinct protection strategies.
     * Drives the guidance card shown to the user after connection.
     *
     * Classification is based solely on advertised service UUIDs and device name —
     * no writes or authentication probes are performed.
     */
    enum class BmsManufacturer {
        /**
         * Daly (all models), Grenergy/BAT-BMS, Lossigy FFE0, Epoch, and any
         * FFE0/FFF0 device with no recognised name.
         * No hardware password support. Channel lock is the only available defense.
         */
        CHANNEL_LOCK_ONLY,

        /**
         * JBD / Overkill Solar device (identified by FF00 service UUID).
         * These devices support a hardware password that permanently blocks
         * unauthorised connections — even without BMS Guardian running.
         * User is guided to set one via the official Xiaoxiang BMS app.
         */
        JBD,

        /**
         * Unknown device type — treat as channel-lock-only conservatively.
         */
        UNKNOWN
    }

    /**
     * Classify a connected device into a BmsManufacturer based on
     * the primary service UUID and device advertising name.
     *
     * Called by GattManager after services are discovered.
     * No authentication or write operations are performed.
     */
    fun classifyManufacturer(
        serviceUuids: List<UUID>,
        deviceName: String?
    ): BmsManufacturer {
        val name = deviceName?.uppercase() ?: ""

        // JBD / Overkill Solar — identified by FF00 service UUID.
        // These devices support hardware password protection.
        if (serviceUuids.contains(UUID_SERVICE_FF00)) {
            return BmsManufacturer.JBD
        }

        // Daly variants
        if (name.startsWith("DALY") || name.startsWith("DL-") ||
            name.startsWith("DT-") || name.startsWith("JHB-")) {
            return BmsManufacturer.CHANNEL_LOCK_ONLY
        }

        // Grenergy / BAT-BMS
        if (name.startsWith("BAT-BMS")) return BmsManufacturer.CHANNEL_LOCK_ONLY

        // Epoch Li-ion
        if (name.matches(Regex("H\\d{2}EBP.*"))) return BmsManufacturer.CHANNEL_LOCK_ONLY

        // FFE0 or FFF0 service with no name match — conservative fallback
        if (serviceUuids.contains(UUID_SERVICE_FFE0) ||
            serviceUuids.contains(UUID_SERVICE_FFF0) ||
            serviceUuids.contains(UUID_SERVICE_DALY_NATIVE)) {
            return BmsManufacturer.CHANNEL_LOCK_ONLY
        }

        return BmsManufacturer.UNKNOWN
    }
}