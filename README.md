# BMS Guardian

**A prototype Android app defending e-rickshaws from a live Bluetooth attack affecting thousands of vehicles across India.**

> ⚠️ **This is a prototype.** It has not been tested on real BMS hardware. It was built to validate a defensive concept and demonstrate that the channel-lock approach is technically viable. It is not production ready and is not available on the Play Store.

---

## The Problem

Battery Management System (BMS) modules widely deployed in Indian e-rickshaws include a Bluetooth Low Energy (BLE) radio that operates with no connection authentication. Anyone within approximately 15 metres can connect using freely available apps and remotely toggle off the battery's discharge function — cutting power to the vehicle instantly.

This is an industry-wide issue with the BLE protocol implementation used across many BMS modules. The vulnerability is not unique to any single manufacturer — it is a result of how these modules ship by default, with authentication disabled.

This is not a theoretical vulnerability. The attack takes under one second to execute and requires no technical skill.

---

## The Defense

BMS Guardian exploits a fundamental property of BLE: **a peripheral device can only hold one active GATT connection at a time.**

By connecting to the BMS first and holding that connection open continuously, BMS Guardian occupies the only available slot. When an attacker tries to connect, the BMS has no slot to offer — the connection is refused before any command can be sent.

This is called a **channel lock**.

---

## What This App Does

- Scans for known vulnerable BMS devices by service UUID and device name
- Connects to the BMS and holds the GATT connection open continuously
- Reconnects immediately on any disconnection (zero-delay — attackers act in under 1 second)
- Detects if a BMS module supports multiple simultaneous connections and warns the user
- Classifies the connected device and shows manufacturer-specific guidance
- For JBD devices: guides the user to set a permanent hardware password via the official Xiaoxiang BMS app
- For all other devices: confirms channel lock is active and advises keeping the app running
- Runs as a foreground service that persists across app close and device reboot
- Supports English, Hindi (हिंदी), and Bengali (বাংলা)

---

## What This App Does NOT Do

- **Does not write any commands to the BMS.** The connection is entirely passive. BMS Guardian holds the channel open by maintaining a GATT connection — it sends no discharge commands, no configuration changes, and no operational control of any kind.
- **Does not modify BMS settings or firmware.**
- **Does not change BMS passwords.** For JBD devices, it guides the user to the official manufacturer app to do this themselves.
- **Does not guarantee protection** against BMS modules that support multiple simultaneous connections (see Limitations).
- **Does not fix the underlying vulnerability.** The root cause is in how BLE authentication is configured on the hardware. This app works around it at the software level.

---

## Supported BMS Devices

Detection is based on BLE service UUIDs and advertised device name prefixes. The following are theoretically supported based on technical research into commonly deployed BMS modules. **None have been confirmed on real hardware.**

| Manufacturer | Name Prefixes | Service UUID |
|---|---|---|
| Daly Smart BMS (legacy) | `DALY`, `DL-`, `DT-`, `JHB-` | `FFE0` |
| Daly Smart BMS (modern) | `DALY`, `DL-`, `DT-`, `JHB-` | `FFF0` |
| Daly Smart BMS (native) | `DALY`, `DL-`, `DT-`, `JHB-` | `F000FFC0-0451-4000-6000-000000000000` |
| JBD / Overkill Solar | `JBD-` | `FF00` |
| Grenergy / BAT-BMS | `BAT-BMS` | `FFE0` |
| Lossigy (FFE0 variant) | `LOS` | `FFE0` |
| Lossigy (JBD variant) | `LOS` | `FF00` |
| Epoch Li-ion | `HxxEBP` (e.g. `H12EBP`) | `FFE0` |
| Generic HM-10 module | `BMS` | `FFE0` |

---

## Limitations

These are real, known limitations. They are documented here honestly because this is a security tool and accuracy matters.

**No real hardware testing**
All testing was performed using nRF Connect on a secondary Android device simulating BMS advertisement and GATT services. The app has never been connected to a real e-rickshaw BMS. Real hardware may behave differently — different connection timing, different GATT discovery behavior, OEM BLE stack quirks.

**Multi-connection BMS modules**
Some BMS modules support more than one simultaneous GATT connection. On these devices, channel lock alone does not fully block an attacker. BMS Guardian detects this condition and warns the user, but cannot prevent the attack on its own.

**OEM background process killing**
Android device manufacturers aggressively kill background services to save battery. BMS Guardian includes guided battery optimization setup for major OEMs, but cannot guarantee the service stays alive on all devices under all conditions.

**Requires a smartphone**
This app requires a modern Android smartphone running alongside the vehicle. It is not a standalone hardware solution.

**Android version support**
Tested on iQOO Neo 7 (Android 13+). Known issue: does not work correctly on Redmi 9A (Android 10). Lower Android version support is planned but not yet implemented.

**Startup attack window**
There is a brief window between device power-on and BMS Guardian establishing its GATT connection during which an attacker could connect. This window is typically 1–5 seconds depending on device BLE stack speed.

**Cannot patch the underlying vulnerability**
The root cause is in the BMS hardware configuration. BMS Guardian works around it — it does not fix it. A permanent fix requires changes at the firmware or hardware level.

---

## Build and Install

BMS Guardian is not on the Play Store. You must build from source.

**Requirements**
- Android Studio Hedgehog or newer
- JDK 21 (Temurin recommended)
- Android device running API 29 (Android 10) or higher with Bluetooth LE support

**Steps**
```bash
git clone https://github.com/Voidmonk16/bms-guardian.git
cd bms-guardian
```
Open the project in Android Studio, connect your device, and run via the Run button or:
```bash
./gradlew installDebug
```

**Permissions required at runtime**
- Bluetooth Scan and Connect (Android 12+)
- Post Notifications (Android 13+)
- Fine Location (Android 10–11 only, required for BLE scan)

---

## Testing Without a Real BMS

You can simulate a BMS using nRF Connect on a secondary Android device.

**Simulate a Daly/generic BMS (channel lock test)**
1. On the secondary device, open nRF Connect → Advertiser tab → create new advertisement
2. Add service UUID: `0000ffe0-0000-1000-8000-00805f9b34fb`
3. Set local name: `DALY-BMS`
4. Start advertising
5. On your main device, start BMS Guardian — it should detect and connect, showing "Vehicle Protected"
6. Try connecting from a third device using any BLE scanner — it should be refused

**Simulate a JBD BMS (guidance card test)**
Requires a device with nRF Connect GATT Server support:
1. Create advertisement with service UUID: `0000ff00-0000-1000-8000-00805f9b34fb`
2. Add GATT server with the same FF00 service
3. Start advertising
4. BMS Guardian should connect and show the green JBD guidance card pointing to the Xiaoxiang app

---

## Project Status

This project is under active development. Current state:

- ✅ Core channel-lock defense implemented
- ✅ BLE scan with UUID and name filtering
- ✅ Zero-delay reconnect on disconnect
- ✅ Multi-connection detection and warning
- ✅ Manufacturer classification and guidance cards
- ✅ Foreground service with boot persistence
- ✅ OEM battery optimization guided setup
- ✅ Hindi and Bengali localisation
- ✅ BLE lifecycle audit completed (July 2026)
- ✅ All write operations removed — app is fully passive
- ⬜ Real BMS hardware testing
- ⬜ Android 10 support fix
- ⬜ Play Store release

---

## Architecture

Single activity + foreground service architecture. No fragments, no third-party BLE libraries. Full architecture overview in [`ARCHITECTURE.md`](ARCHITECTURE.md).

---

## Security

This project handles BLE security for physical vehicles. If you find a vulnerability, please read [`SECURITY.md`](SECURITY.md) before disclosing publicly.

---

## Contributing

Read [`CONTRIBUTING.md`](CONTRIBUTING.md) before submitting a pull request. PRs that add write operations to the BMS will be rejected regardless of stated intent.

---

## License

Apache 2.0 — see [`LICENSE`](LICENSE).

---

## Author

Muthu Vignesh S — Independent developer, Tamil Nadu, India
Built as a proof-of-concept for responsible disclosure and defensive security research

*July 2026*