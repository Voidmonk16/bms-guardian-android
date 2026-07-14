# Limitations

This document is a complete, honest record of what BMS Guardian cannot do, has not been tested against, and may fail at. It exists because this is a security tool — overclaiming its effectiveness could give a driver false confidence in a situation where their vehicle's safety is at stake.

If you are evaluating this project for real-world deployment, read this document in full before drawing any conclusions.

---

## 1. No Real Hardware Testing

This is the most important limitation.

BMS Guardian has never been connected to a real e-rickshaw BMS module. All testing was done using nRF Connect on a secondary Android device (Redmi 9A) simulating BMS advertisement and GATT services. The core logic — scanning, connecting, holding the GATT slot, detecting multi-connection modules — has been verified to work against a simulation. Whether it works against real hardware is unknown.

Real BMS hardware may differ from simulation in ways that matter:

- Advertisement intervals may be longer or shorter, affecting scan detection speed
- GATT service discovery may behave differently under real BMS firmware
- Connection timing may differ, affecting the startup window
- Some BMS modules may reset or disconnect in response to an unexpected GATT connection
- OEM BLE stack behavior on the vehicle driver's actual phone may differ from test devices

**Until real hardware testing is completed, this app should be treated as a proof-of-concept, not a deployable solution.**

---

## 2. Multi-Connection BMS Modules

Some BMS modules support more than one simultaneous GATT connection. On these devices, channel lock does not work — an attacker can connect even while BMS Guardian holds its connection.

BMS Guardian attempts to detect this condition by monitoring whether the connected device continues advertising after the connection is established. If it does, the app reports `isMultiConnectionModule = true` and shows a warning to the user.

However this detection is not guaranteed to catch all multi-connection capable modules. A module that stops advertising after the first connection but still accepts a second would not be detected.

There is no software fix for this. Hardware-level protection is required for these devices.

---

## 3. Startup Attack Window

There is a window between vehicle power-on and BMS Guardian establishing its GATT connection during which the BMS slot is empty and an attacker could connect first.

The size of this window depends on:
- How fast the BMS starts advertising after power-on
- How fast the phone's BLE stack scans and finds the advertisement
- How fast the GATT connection is established

In simulation this window is approximately 1–5 seconds. On real hardware it may be longer.

An attacker who is physically present and actively scanning at the moment the vehicle powers on could win this race. This is a fundamental limitation of the channel-lock approach as a phone app — it cannot occupy the slot before it knows the device exists.

---

## 4. OEM Background Service Killing

Android device manufacturers aggressively terminate background services to conserve battery. If the OS kills `BmsGuardianService`, the GATT connection drops and the BMS slot becomes available to attackers — without any visible indication to the driver.

BMS Guardian mitigates this with:
- A foreground service with a persistent notification (harder for the OS to kill)
- A boot receiver that restarts the service after device reboot
- OEM-specific battery optimisation guided setup via `OemHelper`

Despite these measures, service persistence cannot be guaranteed across all devices and OEM firmware versions. Some manufacturers are more aggressive than others. A driver who dismisses the persistent notification may trigger the OS to kill the service.

---

## 5. Requires a Smartphone

BMS Guardian requires a modern Android smartphone running alongside the vehicle at all times. Many e-rickshaw drivers may not have access to a compatible Android smartphone.

This is a fundamental deployment limitation. The channel-lock defense works in principle, but a smartphone-based implementation is not practical for the majority of the target user group without additional infrastructure.

---

## 6. Android Version Support

Tested on:
- iQOO Neo 7 — Android 13 ✅

Known issues:
- Redmi 9A — Android 10 ❌ — does not work correctly, root cause not yet investigated

The app targets API 29 (Android 10) and above. Lower Android version support uses legacy BLE permission handling (`BLUETOOTH`, `BLUETOOTH_ADMIN`, `ACCESS_FINE_LOCATION` with `maxSdkVersion="30"`). This path has not been validated on a real device running Android 10.

Android version compatibility work is deferred until real hardware testing establishes that the core defense works at all.

---

## 7. BLE Device Spoofing

BMS Guardian connects to any device advertising a matching service UUID or device name prefix. It cannot verify that the device is a legitimate BMS — the hardware has no authentication mechanism.

An attacker could advertise a fake BMS with a matching UUID and name, causing BMS Guardian to connect to the attacker's device instead of the real BMS. The real BMS would then be unprotected. BMS Guardian would show "Vehicle Protected" incorrectly.

This attack requires technical sophistication beyond the typical threat actor profile (see `THREAT_MODEL.md`), but it is a real weakness with no software fix.

---

## 8. Broad Device Matching

The scan filter uses broad name prefixes (`BMS`, `DALY`, `H`) and common service UUIDs that are shared across many BLE devices beyond BMS modules. In an environment with many BLE devices, BMS Guardian may attempt to connect to a non-BMS device that happens to match.

The impact is limited — a misidentified connection would be classified as `UNKNOWN`, no writes would occur, and the driver would not be protected until the correct BMS is found. But in a dense BLE environment this could cause repeated failed connections.

---

## 9. Cannot Fix the Underlying Vulnerability

The root cause of this vulnerability is that BMS modules ship with BLE authentication disabled. Channel lock is a workaround, not a fix.

If the BMS manufacturer enables authenticated pairing by default in a firmware update, channel lock becomes unnecessary. If they do not, no amount of software improvement to BMS Guardian changes the fundamental exposure.

A permanent fix requires:
- BMS manufacturers enabling authentication at the firmware level
- Or regulatory requirements mandating authenticated BLE on BMS modules
- Or hardware replacement with modules that do not expose this attack surface

For JBD devices specifically, setting a hardware password via the official Xiaoxiang BMS app provides permanent protection at the device level — even without BMS Guardian running.

---

## 10. AI-Assisted Development and Review

This project was built with significant AI assistance and reviewed using AI-assisted static analysis rather than a formal human security audit. The AI review caught real issues and produced useful fixes, but it is not equivalent to a professional penetration test or independent code review.

The codebase has not been reviewed by a human security professional. Community review is explicitly invited — see `SECURITY.md`.

---

*BMS Guardian — Muthu Vignesh S — July 2026*
*This document will be updated as hardware testing is completed and limitations are resolved or confirmed.*