# BMS Guardian — Threat Model

This document describes the threats BMS Guardian is designed to defend against, the threats it cannot defend against, the assumptions the defense relies on, and the boundaries of the project's responsibility.

---

## 1. What We Are Protecting

**The asset:** An e-rickshaw Battery Management System (BMS) module with an unauthenticated BLE radio.

**The harm:** An attacker connects to the BMS over BLE and toggles off the battery's discharge function, cutting power to the vehicle instantly. This can cause the vehicle to stop mid-traffic, endangering the driver and passengers.

**The owner:** Typically a small-scale e-rickshaw driver with limited technical knowledge and a low-cost smartphone, or no smartphone at all.

---

## 2. Threat Actors

### Primary — Opportunistic pranksters
Based on publicly documented incidents, the most likely attacker is not a sophisticated adversary. The attack requires no technical skill — only downloading a freely available BLE control app and being within 15 metres of the vehicle. The profile is someone acting impulsively for amusement, social media content, or minor disruption.

**Capability:** Low. Uses off-the-shelf apps, no custom tooling.
**Motivation:** Amusement, social media content, minor harassment.
**Proximity required:** Yes — must be physically within ~15 metres.
**Persistence:** Low — unlikely to attempt sustained or repeated attacks.

### Secondary — Targeted harassment
A known individual (rival, disgruntled person) deliberately targeting a specific driver.

**Capability:** Low to medium. Still likely using off-the-shelf apps.
**Motivation:** Disruption of livelihood, harassment.
**Proximity required:** Yes.
**Persistence:** Medium — may attempt multiple times.

### Out of scope — Nation-state or sophisticated adversary
BMS Guardian does not claim to defend against a determined, technically sophisticated attacker with custom BLE tooling, signal amplification equipment, or the ability to exploit lower-level Bluetooth stack vulnerabilities. This threat profile does not match the real-world attack context for e-rickshaw BMS modules.

---

## 3. The Attack BMS Guardian Defends Against

**Attack name:** BLE GATT connection hijack — discharge disable

**How it works:**
1. Attacker scans for BLE devices advertising known BMS service UUIDs (FFE0, FF00, FFF0)
2. Attacker connects to the BMS using a freely available app
3. Attacker sends a MOSFET control command disabling battery discharge
4. Vehicle loses power instantly

**Time to execute:** Can typically be executed in under one second once connected, though this may vary by phone and BMS firmware.
**Range:** Approximately 15 metres under normal conditions.
**Skill required:** Minimal — downloading a freely available BLE control app is sufficient.
**Root cause:** BMS modules ship with BLE authentication disabled. No pairing, no PIN, no challenge-response — any device can connect.

**How BMS Guardian defends:**
BLE peripherals can only hold one active GATT connection at a time. BMS Guardian connects first and holds that slot open continuously. When an attacker attempts to connect, the BMS has no available slot and refuses the connection before any command can reach it.

This is a **channel lock** — a passive defense that exploits a fundamental BLE constraint rather than requiring changes to the BMS hardware or firmware.

---

## 4. What BMS Guardian Does and Does Not Do

### What it does
- Connects to the BMS over BLE and holds the GATT connection slot
- Reconnects immediately on any disconnection (zero delay)
- Monitors for multi-connection capable modules and warns the user
- Classifies the device and provides manufacturer-specific guidance
- Runs as a persistent foreground service

### What it does not do
- **Sends zero commands to the BMS.** No writes, no discharge commands, no configuration changes. The connection is entirely passive. This has been verified by code audit — the codebase contains no `writeCharacteristic` calls.
- **Does not read battery data.** BMS Guardian does not access or display any BMS telemetry.
- **Does not modify BMS settings or firmware.**
- **Does not authenticate to the BMS.** Classification is based solely on advertised service UUIDs and device name — no probing, no handshake.

---

## 5. Trust Boundaries

```
[ Driver's smartphone ]
        |
        | BLE (read-only GATT connection, no writes)
        |
[ BMS Module ]
        |
        | Hardware
        |
[ Battery / MOSFET ]
```

BMS Guardian operates entirely within the smartphone. It crosses one boundary: a BLE GATT connection to the BMS. That connection is passive — it holds the slot open and listens for unexpected notifications. Nothing is written across this boundary.

The BMS module itself is untrusted hardware. BMS Guardian makes no assumptions about its firmware correctness, its advertised name accuracy, or its behavior beyond what BLE protocol guarantees.

---

## 6. Assumptions the Defense Relies On

These assumptions must hold for the channel lock to work. If they do not hold, BMS Guardian cannot guarantee protection.

| Assumption | What happens if it fails |
|---|---|
| The BMS supports only one GATT connection at a time | Attacker can connect simultaneously. BMS Guardian detects this and warns the user but cannot block the attack. |
| BMS Guardian's connection is established before the attacker's | There is a startup window (1–5 seconds) during which the slot is empty. An attacker present at startup could connect first. |
| The foreground service stays alive | If the OS kills the service, the slot is released. OEM battery optimization is the primary risk here. |
| The BLE connection is not spoofable at the GATT level | A device spoofing the BMS MAC could potentially cause BMS Guardian to connect to the wrong device. Classification would return UNKNOWN and no write would occur. |
| The smartphone remains within BLE range of the BMS | If the driver walks away with their phone, the connection drops. |

---

## 7. Known Weaknesses and Mitigations

### Multi-connection BMS modules
**Weakness:** Some BMS modules (notably JDY-10M and similar mesh-capable firmware) support multiple simultaneous GATT connections. Channel lock does not work against these.

**Detection:** BMS Guardian monitors whether the connected device continues advertising after connection. If it does, it reports `isMultiConnectionModule = true` and shows a warning to the user.

**Mitigation available in app:** Warning shown. User is advised to seek a hardware-level solution.

**Full mitigation:** Not possible in software alone for these modules.

---

### Startup attack window
**Weakness:** Between vehicle power-on and BMS Guardian establishing its GATT connection, the BMS slot is empty. An attacker monitoring for the device could connect during this window.

**Window size:** Approximately 1–5 seconds depending on smartphone BLE stack speed and BMS advertisement interval.

**Mitigation available in app:** Boot receiver restarts the service automatically on device reboot. Zero-delay reconnect minimises the window after any disconnection.

**Full mitigation:** Not possible in software. A hardware dongle that powers on with the vehicle and connects before any smartphone could is the correct solution.

---

### OEM background service killing
**Weakness:** Android OEM firmware (Samsung One UI, MIUI, ColorOS, etc.) aggressively terminates background services to conserve battery. If the service is killed, the GATT connection drops and the BMS slot becomes available to attackers.

**Mitigation available in app:** Foreground service with persistent notification. OEM-specific battery optimization guided setup via `OemHelper`. Boot receiver re-launches on reboot.

**Full mitigation:** Cannot be guaranteed. Varies by device, OEM version, and user settings.

---

### BLE device spoofing
**Weakness:** An attacker could advertise a fake BMS with a matching UUID and name, causing BMS Guardian to connect to the attacker's device instead of the real BMS.

**Impact:** BMS Guardian would hold a connection to the fake device. The real BMS would be unprotected. The attacker's device would then be free to connect to the real BMS.

**Detection:** The fake device would be classified as UNKNOWN (no real GATT services matching known BMS profiles) or as a known type (if the attacker replicates the GATT server). Either way, BMS Guardian would show "Vehicle Protected" incorrectly.

**Mitigation available in app:** None currently. This requires device-level authentication which the BMS hardware does not support.

**Likelihood:** Low. Requires the attacker to be technically sophisticated and to specifically target BMS Guardian rather than simply connecting to the real BMS directly.

---

## 8. Threats Outside BMS Guardian's Scope

These are real threats to e-rickshaw safety that BMS Guardian does not address and does not claim to address.

- **Physical vehicle tampering** — not a BLE attack
- **BMS firmware vulnerabilities** — requires manufacturer action
- **Bluetooth stack exploits** — below the GATT layer, outside app scope
- **Signal jamming** — disrupting BLE to force disconnection
- **Social engineering** — convincing the driver to stop the app
- **Smartphone theft** — attacker takes the phone, connection drops

---

## 9. Responsible Use and Misuse

BMS Guardian is published as open source to enable community testing, real-hardware validation, and security research. The public codebase contains no `writeCharacteristic` calls, no discharge commands, no BMS write operations, and no MOSFET control logic.

The codebase has been reviewed using AI-assisted static analysis. It has not been formally audited by an independent human security professional. Community review is welcome and encouraged.

**Misuse:** Adding write operations, discharge commands, or any capability that interacts with BMS operational state is outside the intended scope of this project. Pull requests introducing such capabilities will not be accepted. The project authors do not authorise, encourage, or accept responsibility for any such modification made in a fork.

**If you find a real BMS with this vulnerability:** Please follow responsible disclosure. Contact the manufacturer. In India, CERT-In ([https://www.cert-in.org.in](https://www.cert-in.org.in)) is the appropriate body for coordinated disclosure of vulnerabilities in critical infrastructure.

**Liability:** The project authors are not liable for misuse of this software by third parties who modify it beyond its stated defensive purpose. The original codebase provides no capability to attack a BMS — any attack capability introduced through modification is the sole responsibility of the person who introduced it. This is consistent with established open source legal precedent for defensive security tools.

---

## 10. What a Real Fix Looks Like

BMS Guardian is a workaround, not a fix. The root cause is that BMS modules ship with BLE authentication disabled.

A permanent fix requires one or more of the following:

- **BMS manufacturers enabling BLE authentication** by default — pairing PIN, challenge-response, or connection allow-listing at the firmware level
- **Regulatory requirement** — mandating authenticated BLE on BMS modules sold in India (MeitY / BIS standards)
- **Hardware-level channel occupation** — a dedicated embedded device (e.g. ESP32-based dongle) that powers on with the vehicle, connects before any smartphone could, and holds the slot independently of any OS kill switch
- **JBD users specifically** — setting a hardware password via the official Xiaoxiang BMS app provides permanent protection on that device class even without BMS Guardian running

---

*BMS Guardian — Muthu Vignesh S — July 2026*
*This threat model reflects the prototype state of the project. It will be updated as real hardware testing is completed.*