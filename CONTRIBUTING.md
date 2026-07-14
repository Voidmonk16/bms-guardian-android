# Contributing to BMS Guardian

Thank you for your interest in contributing. This is a solo prototype project built to explore a real security vulnerability affecting e-rickshaw drivers in India. Any genuine improvement is welcome.

One important thing to know upfront: **this app has never been tested on real BMS hardware.** Until that happens, the most valuable contribution anyone can make is real-world testing. Everything else — new device support, language additions, UI improvements — is secondary to knowing whether the core defense actually works.

---

## What Is Most Needed Right Now

In priority order:

### 1. Real hardware testing ← most important
If you have access to an e-rickshaw with a Daly, JBD, Grenergy, or similar BMS module, testing BMS Guardian against it is the single most valuable thing you can do. Please open an issue and describe:
- BMS brand and model
- Service UUID advertised (use nRF Connect to check)
- Whether the app detected and connected to it
- Whether the channel lock held (try connecting with another device while BMS Guardian is connected)
- Any unexpected behavior

Even a "it didn't work" report is useful. That's exactly the kind of information needed to move this project forward.

### 2. Bug reports
If you find a crash, unexpected behavior, or a state the app gets stuck in — open an issue. Include:
- Your device model and Android version
- What you were doing when it happened
- What you expected vs what actually happened
- Logcat output if you can get it (filter by tag `BmsGuardianService`, `GattManager`, `BleScanner`)

### 3. Everything else
Android version compatibility, new BMS device support, additional languages, UI improvements — all of these are welcome, but they are lower priority than knowing whether the app works on real hardware. If the core defense doesn't hold up in real-world testing, everything else needs to be reconsidered first.

---

## How to Contribute Code

### Before writing anything
Open an issue first and explain what you want to change and why. This is not bureaucracy — it is to avoid wasted effort. If the change conflicts with the project's design constraints, it is better to know before writing code.

You do not need to write a formal proposal. A short explanation of the problem and your intended fix is enough. The question to answer is: **why is this change needed?**

### Making a pull request
1. Fork the repository
2. Create a branch for your change
3. Make your change
4. Open a pull request with a clear description of what changed and why
5. Be patient — this is a solo project and review may take a few days

Every pull request will be reviewed carefully. The review process for this project involves both the author and AI-assisted code analysis, specifically to catch anything that could introduce unintended BLE write behavior or security regressions.

---

## Hard Rules — What Will Not Be Accepted

Regardless of intent or explanation, the following will never be merged:

- **Any `writeCharacteristic` call to a BMS device** — the app is passive. It holds a connection. It does not send commands.
- **Any discharge, charge, or MOSFET control logic**
- **Any code that reads or transmits BMS operational data** to a server, analytics service, or any remote endpoint
- **Any network calls, telemetry, or remote logging**
- **Any third-party SDK that phones home** or requires account registration
- **Any capability that could be repurposed to attack a BMS** — if it can be used to harm a driver, it does not belong here

If you believe an exception is genuinely necessary for a defensive purpose, open an issue and make the case. The default answer is no.

---

## What This Project Is

BMS Guardian is:
- A **defensive prototype** — it holds a BLE connection to prevent attackers from connecting
- A **research tool** — built to validate whether channel-lock is viable as a defense
- A **research and responsible disclosure project** — not a commercial product

BMS Guardian is not:
- A BMS configuration tool
- A battery monitoring app
- A vehicle management system
- Production software ready for daily use by drivers

Contributions should stay within the defensive scope of the project.

---

## Reporting Security Issues

Do not open a public issue for security vulnerabilities. Read [`SECURITY.md`](SECURITY.md) first.

---

## No Formal Process Required

This is a first open source project. There is no CLA, no contributor agreement, no formal review board. If your contribution is honest, well-intentioned, and explained clearly — it will get a fair review.

*BMS Guardian — Muthu Vignesh S — July 2026*