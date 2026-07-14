# BMS Guardian — Architecture

This document describes how the app is structured, why key decisions were made, and how the components communicate. It is written for developers who want to understand or contribute to the codebase.

---

## Overview

BMS Guardian is a single-activity Android app built with Jetpack Compose. The UI is a thin shell. The real work happens in a long-running foreground service that manages a BLE GATT connection to the BMS device.

The architecture has three layers:

```
┌─────────────────────────────────┐
│         UI Layer                │
│  MainActivity + HomeScreen      │  ← observes state, sends user actions
├─────────────────────────────────┤
│         State Bridge            │
│       GuardianState             │  ← singleton StateFlow, one-way data flow
├─────────────────────────────────┤
│         Service Layer           │
│  BmsGuardianService             │  ← orchestrator
│  ├── BleScanner                 │  ← scan management
│  └── GattManager                │  ← GATT connection + channel lock
└─────────────────────────────────┘
```

No ViewModel. No data layer. No network. No third-party BLE library.

---

## Package Structure

```
com.bmsguardian.app
├── MainActivity.kt              — Activity, Compose host, permission handling
├── BmsGuardianApp.kt            — Application class, notification channel setup
├── ble/
│   ├── BleScanner.kt            — BLE scan lifecycle, two independent callbacks
│   └── GattManager.kt           — GATT connection, channel lock, timeouts
├── service/
│   └── BmsGuardianService.kt    — Foreground service, wires all components together
├── state/
│   └── GuardianState.kt         — Singleton StateFlow bridge (service → UI)
├── ui/
│   ├── HomeScreen.kt            — Single Compose screen, all UI
│   └── theme/
│       ├── Color.kt             — Indian flag colour palette
│       ├── Theme.kt             — Material3 theme
│       └── Type.kt              — Typography
├── util/
│   ├── BmsDeviceFilter.kt       — BMS UUID/name constants, manufacturer classification
│   └── OemHelper.kt             — OEM battery optimisation deep links
└── receiver/
    └── BootReceiver.kt          — Restarts service on boot and package update
```

---

## Key Architectural Decisions

### No ViewModel — GuardianState instead
The standard Android pattern would use a ViewModel between the service and the UI. This was skipped deliberately. The service runs independently of the activity lifecycle — it outlives the activity. A ViewModel tied to the activity scope cannot reliably receive state from a service that keeps running after the activity is destroyed.

`GuardianState` is a Kotlin `object` (singleton) containing `MutableStateFlow` fields. The service writes to it. The UI observes it via `collectAsState()`. No binding, no broadcast receivers, no AIDL. This is simpler and has zero battery overhead compared to LocalBroadcastManager.

```
Service writes:     GuardianState.updateConnectionState(CONNECTED)
UI reads:           val state by GuardianState.connectionState.collectAsState()
```

### No data layer
BMS Guardian stores nothing. No SharedPreferences, no Room database, no files. There is nothing to persist between sessions — the app reconnects fresh on each start. This was a deliberate choice to minimise the attack surface and keep the codebase small.

### No third-party BLE library
The app uses raw Android BLE APIs (`BluetoothLeScanner`, `BluetoothGatt`, `BluetoothGattCallback`). Third-party BLE libraries were evaluated and rejected because they add abstraction over behavior that this app needs precise control over — specifically the scan filter behavior and the GATT connection slot management. OEM BLE stack quirks also vary enough that a library's abstraction layer can hide problems that need to be handled directly.

### Service is started, not bound
`MainActivity` starts the service with `startForegroundService()`. It does not bind to it. State flows back via `GuardianState`. A `LocalBinder` exists in `BmsGuardianService` for future use but is not currently used by the activity.

---

## Component Responsibilities

### BmsGuardianService
The orchestrator. It owns both `BleScanner` and `GattManager` and wires them together via callbacks. It is the only component that writes to `GuardianState` and updates notifications. Neither `BleScanner` nor `GattManager` knows about `GuardianState` directly — they communicate upward through callbacks passed at construction time.

```kotlin
BmsGuardianService
  ├── creates GattManager(onConnectionStateChanged, onDeviceConnected, 
  │                        onAttackDetected, onManufacturerDetected)
  └── creates BleScanner(onDeviceFound, onScanFailed, onMultiConnectionDetected)
```

### BleScanner
Manages two independent BLE scans:

| Scan | Callback | Flag | Purpose |
|---|---|---|---|
| Device scan | `scanCallback` | `isScanningForDevice` | Find a BMS to connect to |
| Monitor scan | `monitorCallback` | `isMonitoring` | Detect if connected device keeps advertising |

These are separate callback objects and separate flags intentionally. Using a shared callback for both would register it twice in the Android BLE stack — `stopScan()` would only remove one registration, leaking the other until process death.

**Scan filtering note:** `BleScanner` builds a `scanFilters` list from `BmsDeviceFilter.ALL_SERVICE_UUIDS` but both `startScan()` and `startMultiConnectionMonitor()` pass `emptyList()` to the Android BLE stack instead. This is an intentional workaround — several Android OEM BLE stacks fail to match 16-bit advertised UUIDs against 128-bit `ParcelUuid` scan filters, silently dropping valid results. Filtering is instead done manually inside `handleScanResult()` by checking UUIDs and name prefixes against `BmsDeviceFilter` constants. The `scanFilters` field is retained for reference and potential future use when OS-level filtering is reliable.

`connectedDeviceMac` is set by `BmsGuardianService` after finding a device, before connecting. The monitor scan uses it to identify whether an advertisement belongs to the already-connected device (multi-connection detection) or a new one.

### GattManager
Manages the GATT connection lifecycle. Its sole purpose is to hold the connection slot open. It performs **zero write operations**.

States:
```
DISCONNECTED → CONNECTING → CONNECTED → RECONNECTING → CONNECTING → ...
```

On `STATE_CONNECTED`:
1. Cancels connect timeout
2. Calls `discoverServices()` + starts 10s discovery timeout
3. Starts keep-alive loop (re-discovers services every 30s)

On `STATE_DISCONNECTED`:
1. Cancels all timeouts
2. Stops keep-alive
3. Closes GATT
4. Enters `RECONNECTING`
5. Launches reconnect loop

On `onServicesDiscovered`:
1. Cancels discovery timeout
2. Calls `classifyAndReport()` — UUID-based manufacturer classification, no writes
3. Calls `enableAttackMonitoring()` — enables notifications on known characteristics

### GuardianState
```kotlin
object GuardianState {
    val connectionState: StateFlow<ConnectionState>
    val connectedDeviceName: StateFlow<String?>
    val connectedDeviceMac: StateFlow<String?>
    val attackDetected: StateFlow<Boolean>
    val isMultiConnectionModule: StateFlow<Boolean>
    val detectedManufacturer: StateFlow<BmsManufacturer?>
    val connectionTimestamp: StateFlow<Long?>
}
```

All fields are `StateFlow`. The service writes via `update*` functions. The UI collects via `collectAsState()` in `MainActivity` and passes values down to `HomeScreen` as parameters. `GuardianState.reset()` clears everything on stop or destroy.

### BmsDeviceFilter
A constants-only file. No logic beyond classification. Contains:
- Service UUIDs for all known vulnerable BMS types
- `ParcelUuid` wrappers for scan filters
- Characteristic UUIDs for attack monitoring (notify only, never written)
- Device name prefix list
- `classifyManufacturer()` — pure function, no side effects

### OemHelper
Detects the device manufacturer from `Build.MANUFACTURER` and returns a list of `OemSetupStep` objects — each containing a human-readable instruction and an optional `Intent` to the relevant OEM battery settings screen. Supports Samsung, Xiaomi, Realme, Oppo, Huawei, OnePlus, Vivo, and stock Android.

### BootReceiver
Exported broadcast receiver listening for `ACTION_BOOT_COMPLETED` and `ACTION_MY_PACKAGE_REPLACED`. Before starting the service, it checks that `BLUETOOTH_SCAN` and `BLUETOOTH_CONNECT` permissions are granted — avoiding a crash on boot if the user hasn't opened the app yet.

---

## Data Flow

### Normal connection flow
```
BleScanner.scanCallback.onScanResult()
  └── BmsGuardianService.onDeviceFound()
        ├── bleScanner.stopScan()
        ├── bleScanner.connectedDeviceMac = mac
        └── gattManager.connect(device)
              └── gattCallback.onConnectionStateChange(CONNECTED)
                    ├── BmsGuardianService.onConnectionStateChanged(CONNECTED)
                    │     ├── GuardianState.updateConnectionState(CONNECTED)
                    │     └── bleScanner.startMultiConnectionMonitor()
                    ├── BmsGuardianService.onDeviceConnected(name, mac)
                    │     └── GuardianState.updateConnectedDevice(name, mac)
                    ├── gatt.discoverServices()
                    └── gattCallback.onServicesDiscovered()
                          ├── classifyAndReport()
                          │     └── BmsGuardianService.onManufacturerDetected()
                          │           └── GuardianState.updateManufacturer()
                          └── enableAttackMonitoring()
```

### Attack detection flow
```
gattCallback.onCharacteristicChanged()
  ├── BmsGuardianService.onAttackDetected()
  │     ├── GuardianState.reportAttack()
  │     ├── updateNotification("🚨 Attack Detected!")
  │     └── sendAttackAlert()  ← separate high-priority notification
  └── scheduleAttackClear()    ← auto-clears GuardianState after 30s
```

### Reconnect flow
```
gattCallback.onConnectionStateChange(DISCONNECTED)
  ├── cancelAllTimeouts()
  ├── stopKeepAlive()
  ├── closeGatt()
  ├── state = RECONNECTING
  └── reconnectJob = launch(IO) {
        loop every 3s (7s after attempt 3):
          startConnectTimeout(15s)
          connectToDevice()  ← closeGatt() first, then connectGatt()
      }
```

### Stop flow
```
BmsGuardianService.ACTION_STOP
  ├── isStopping = true        ← prevents scan restart in DISCONNECTED handler
  ├── GuardianState.reset()
  ├── bleScanner.stopScan()
  ├── bleScanner.clearConnectedDevice()
  ├── gattManager.disconnect()
  ├── cancelAlertNotifications()
  ├── stopForeground(REMOVE)
  └── stopSelf()
```

---

## Threading Model

| Context | Thread |
|---|---|
| BLE scan callbacks | Android BLE callback thread |
| GATT callbacks | Android BLE callback thread |
| Coroutine scope | `Dispatchers.IO` + `SupervisorJob` |
| Reconnect loop | `Dispatchers.IO` |
| `connectToDevice()` in reconnect | Dispatched to `Dispatchers.Main` |
| Timeout jobs | `serviceScope` (IO) |
| UI state collection | Main thread via Compose |

BLE callbacks arrive on a dedicated Android thread, not Main. All state writes to `GuardianState` (which uses `MutableStateFlow`) are thread-safe. Coroutine jobs are children of `serviceScope` and are all cancelled when `serviceScope.cancel()` is called in `onDestroy()`.

---

## Timeout Chain

Three timeout jobs prevent the app from hanging indefinitely in any async BLE operation:

```
connect() called
  └── startConnectTimeout(15s)
        if fires → closeGatt() → RECONNECTING → reconnectImmediately()
        if STATE_CONNECTED arrives → cancelConnectTimeout()

STATE_CONNECTED
  └── startServiceDiscoveryTimeout(10s)
        if fires → triggerDisconnectAndRestart()
        if onServicesDiscovered arrives → cancelServiceDiscoveryTimeout()
```

`triggerDisconnectAndRestart()` is a shared recovery path for all mid-session failures. It cancels all timeouts, stops keep-alive, and calls `gatt.disconnect()`, which triggers `STATE_DISCONNECTED` and the normal reconnect loop.

---

## Notification Architecture

Three notification IDs are in use:

| ID | Purpose | Behaviour |
|---|---|---|
| 1001 | Foreground service status | Persistent, updated on every state change |
| 1002 | Attack alert | High priority, auto-cancel, sound/vibration |
| 1003 | Multi-connection warning | High priority, auto-cancel |

The foreground notification uses `IMPORTANCE_LOW` — silent, no sound, no vibration. It exists to satisfy Android's foreground service requirement and to give the user a persistent status indicator and a Stop button. Alert notifications (1002, 1003) use `PRIORITY_HIGH` to break through Do Not Disturb for genuine security events.

All alert notifications are cancelled in `cancelAlertNotifications()`, called on both `ACTION_STOP` and `onDestroy()`.

---

## Manufacturer Classification

`BmsDeviceFilter.classifyManufacturer()` is a pure function called after service discovery. It takes the list of discovered service UUIDs and the device name and returns one of three values:

```
FF00 service UUID present        → BmsManufacturer.JBD
DALY/DL-/DT-/JHB- name prefix   → CHANNEL_LOCK_ONLY
BAT-BMS name prefix              → CHANNEL_LOCK_ONLY
HxxEBP name pattern              → CHANNEL_LOCK_ONLY
FFE0 / FFF0 / DALY_NATIVE UUID   → CHANNEL_LOCK_ONLY
no match                         → UNKNOWN
```

This drives the guidance card shown on `HomeScreen`:
- `JBD` → green card, link to Xiaoxiang BMS app for hardware password setup
- `CHANNEL_LOCK_ONLY` → blue card, advise keeping app running
- `UNKNOWN` → no card shown

No writes are performed during or after classification.

---

## What Is Intentionally Absent

| Missing | Reason |
|---|---|
| ViewModel | GuardianState singleton handles service→UI bridge more cleanly |
| Data persistence | Nothing to persist — app reconnects fresh each time |
| Third-party BLE library | Need precise control over scan filters and GATT behavior |
| Network calls | No telemetry, no analytics, no remote logging — by design |
| Exponential backoff on reconnect | Attackers act in under 1 second — backoff creates attack windows |
| BLE write operations | Removed entirely — the connection is passive |

---

*BMS Guardian — Muthu Vignesh S — July 2026*
*Reflects codebase state after BLE lifecycle audit, July 2026.*