# Security Policy

BMS Guardian is a defensive research prototype. Security reports that improve the safety, reliability, or correctness of the application are welcome. Because this project interacts with physical systems, please practice responsible disclosure and avoid publishing exploit details before affected parties have had an opportunity to respond.

---

## A Note From the Developer

I am an independent developer from Tamil Nadu, India. I built this project because I noticed a real vulnerability affecting e-rickshaw drivers in India and wanted to see if a software defense was possible. I have no commercial interest in this project — it is a responsible disclosure effort, nothing more.

I do not have access to real BMS hardware or e-rickshaw vehicles for testing due to limited local availability. Everything tested so far has been simulated using nRF Connect on a secondary Android device. This means the app is a prototype and real-world behavior on actual hardware is unverified.

Any help — code review, hardware testing, security feedback, or documentation improvements — is genuinely welcome. This is exactly the kind of project that benefits from community eyes.

---

## Reporting a Vulnerability

**Preferred method:** GitHub private vulnerability reporting
Use the **"Report a vulnerability"** button on the [Security tab] of this repository. This keeps the report private until it is resolved.

**Alternative:** Email
[vymoirstudio@gmail.com](mailto:vymoirstudio@gmail.com)
Please include "BMS Guardian Security" in the subject line.

**Response timeline:**
- Acknowledgement: within 3 days
- Fix or status update: best effort — this is a solo project maintained alongside other work. Complex issues may take longer. I will communicate openly if a fix is going to take time.

**What to include in your report:**
- Description of the issue
- Steps to reproduce
- Which file or function is affected
- What the impact could be
- If relevant, a suggested fix

---

## Scope

### In Scope

These are issues I want to know about:

- Any bug in BMS Guardian that causes it to write data to a BMS device unintentionally
- Any behavior that could expose user data or device identifiers beyond what is documented
- Android security issues — permission misuse, service exposure, insecure intents
- Crashes or state machine failures that leave the vehicle unprotected without notifying the user
- Issues with the foreground service lifecycle that silently drop the GATT connection
- BMS hardware vulnerabilities discovered while using this project as a research tool — I cannot fix these myself but will provide CERT-In guidance and help document them

### Out of Scope

These are known limitations or intentional design decisions. Please do not report them as vulnerabilities:

- **BLE device spoofing** — BMS Guardian connects to any device advertising a matching UUID or name prefix. It cannot authenticate BMS devices because the hardware has no authentication mechanism. This is the root cause of the vulnerability this app defends against, not a bug in the app. It is documented in `THREAT_MODEL.md`.
- **No BLE session authentication** — The app cannot verify that the connected device is the legitimate BMS. This is a hardware constraint, not a software oversight.
- **Broad UUID and name prefix matching** — The matching heuristics are intentionally broad to cover the range of affected BMS models. Tightening them would require per-device allow-listing which is not feasible without real hardware testing.
- **Zero-delay reconnect** — The aggressive reconnect behavior is intentional. Attackers can connect in under one second. Any backoff strategy would create attack windows.
- **No Play Store release hardening** — Minification and obfuscation are not enabled because this is a prototype not currently published to the Play Store.

---

## Known Issues — Do Not Report

The following issues were identified during an AI-assisted code audit conducted in July 2026. They are documented here so researchers do not spend time reporting things already known and addressed.

| Finding | Status |
|---|---|
| Hard-coded BLE write payload (`JBD_AUTH_FRAME`) in `BmsDeviceFilter.kt` | **Fixed** — write logic removed entirely. Zero `writeCharacteristic` calls exist in the current codebase. |
| MAC addresses and device names logged in production builds | **Fixed** — all device identifiers gated behind `BuildConfig.DEBUG`. |
| `android:allowBackup` not set for API 29/30 | **Fixed** — `android:allowBackup="false"` added to manifest. |
| `BootReceiver` `exported="false"` breaking boot restart on API 31+ | **Fixed** — changed to `exported="true"` with documented rationale. |
| BLE lifecycle bugs — duplicate reconnect loops, GATT object leaks, shared scan callback conflict | **Fixed** — full lifecycle audit completed July 2026. |
| Missing connection timeouts (connectGatt, discoverServices) | **Fixed** — 15s connect timeout and 10s service discovery timeout added. |
| BLE peer trust / spoofable device matching | **Known limitation** — hardware constraint, cannot be fixed in software. Documented in `THREAT_MODEL.md`. |
| Aggressive reconnect behavior | **Intentional design** — required for the defense to work. Documented. |

---

## Audit History

| Date | Type | Conducted By | Outcome |
|---|---|---|---|
| July 2026 | AI-assisted static analysis | Claude (Anthropic) | 7 findings identified. Critical finding (BLE write) fixed. All others addressed or documented as known limitations. |

**No formal human security audit has been conducted.** The AI-assisted review is useful but not equivalent to a professional penetration test or formal verification. Independent security review is welcome and encouraged.

---

## BMS Hardware Vulnerabilities

If you discover a vulnerability in BMS hardware while using this project as a research tool, please consider responsible disclosure to:

- **The manufacturer directly** — contact details are usually available on the manufacturer's website
- **CERT-In (India)** — [https://www.cert-in.org.in](https://www.cert-in.org.in) — may be an appropriate body for coordinated disclosure where applicable.

I am happy to assist document findings or provide context about the BLE attack surface if it helps with a disclosure.

---

## What This Project Will Never Accept

Regardless of stated intent, the following will not be merged into this project:

- Any `writeCharacteristic` call to a BMS device
- Any discharge, charge, or MOSFET control commands
- Any code that interacts with BMS operational state beyond holding a passive GATT connection

If you believe a write operation is necessary for a legitimate defensive purpose, open an issue and explain the reasoning before writing any code. The default answer is no.

---

*BMS Guardian — Muthu Vignesh S — July 2026*