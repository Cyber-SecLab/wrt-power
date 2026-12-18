# WrtPower

English | [简体中文](README.md)

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-green.svg)](app/build.gradle.kts)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0-purple.svg)](build.gradle.kts)

A minimalist, lightweight Android utility to safely **reboot** or **shut down** OpenWrt / GL.iNet routers and soft routers over local SSH — built for portable routers that are frequently unplugged.

---

## Key Features

- **One-Tap Reboot & Safe Shutdown**: Large action buttons with confirmation dialogs to prevent accidental taps.
- **Dual Shutdown Modes (Hardware & Soft Routers)**:
  - **Hardware Router Safe Halt (Default, Recommended)**: Solves the issue where standard `poweroff` triggers a watchdog or firmware reboot on GL.iNet / MediaTek Filogic routers. Executes a 4-step safe halt (disarm watchdog → `sync` → remount `/overlay` read-only → `halt -f`) so unplugging power causes zero flash/filesystem damage.
  - **Standard Poweroff (`poweroff`)**: For x86 / ARM soft routers or standard Linux devices that support true ACPI/hardware power-off (`sync; /sbin/poweroff`).
- **Custom SSH Port**: Supports configurable SSH ports (default `22`) for routers with non-standard SSH configurations.
- **Launcher App Shortcuts**: Long-press the app icon to jump straight to **Reboot** or **Power Off**, or drag them onto your home screen as standalone shortcuts.
- **Hardware-Backed Credential Encryption**: Encrypts saved credentials using **AES-256-GCM** with keys stored in Android Keystore (TEE / StrongBox, non-exportable). Includes an optional "Save credentials" checkbox and disables Android cloud/local backup (`allowBackup=false`).
- **Zero Bloat**: Requests only the `INTERNET` permission. No analytics, no ads, no background services.

---

## Device Compatibility

| Router Type | Reboot | Power Off | Recommended Shutdown Mode |
|---|---|---|---|
| **GL.iNet 3.x / 4.x Series** (tested on **GL-MT3600BE** / GL 4.9.0) | ✅ | ✅ | Hardware Router Safe Halt |
| **Generic OpenWrt / ImmortalWrt Hardware Routers** (SquashFS + OverlayFS) | ✅ | ✅ | Hardware Router Safe Halt |
| **x86 / ARM Soft Routers** (OpenWrt ext4, iStoreOS, standard Linux) | ✅ | ✅ | Standard Poweroff (`poweroff`) |
| **Asuswrt-Merlin / Padavan / DD-WRT** (SSH must be enabled) | ⚠️ Usually works | ⚠️ Depends on BusyBox | Test per device |
| **Closed-Source Stock Consumer Routers** (TP-Link, Xiaomi, Huawei, Netgear, etc.) | ❌ | ❌ | Not supported (no SSH access) |

---

## How It Works

### 1. Why Does Standard `poweroff` Reboot Instead of Shutting Down?

On hardware routers such as the GL-MT3600BE (MediaTek Filogic):
1. The hardware watchdog (`mtk-wdt`, 30s timeout) will force a hardware reset if left active after the OS halts.
2. The underlying firmware (ARM Trusted Firmware / PSCI) lacks a physical power-cut circuit, so `Power down` via `procd` falls back to a reboot.

To address this, **Hardware Router Safe Halt** runs:

```sh
ubus call system watchdog '{"magicclose":true}' >/dev/null 2>&1;
ubus call system watchdog '{"stop":true}' >/dev/null 2>&1;
sync; mount -o remount,ro /overlay >/dev/null 2>&1; sync; /sbin/halt -f
```

- Safely disarms the hardware watchdog via `ubus` (silently skipped if no watchdog exists);
- Flushes dirty buffers (`sync`) and remounts the writable flash partition `/overlay` as read-only (`ro`);
- Calls `/sbin/halt -f` to bypass `procd` and halt the kernel directly.
- Once Wi-Fi drops, the system is safely halted (power LEDs may remain lit due to hardware design) and you can unplug the power cable without risking flash corruption. Plugging power back in boots normally.

### 2. SSH Cipher Compatibility

Dropbear SSH on modern OpenWrt / GL.iNet routers negotiates `ed25519`, `curve25519-sha256`, and `chacha20-poly1305`. Since Android's built-in JCA provider lacks full support for these algorithms, WrtPower bundles [mwiede/jsch](https://github.com/mwiede/jsch) alongside [BouncyCastle (`bcprov-jdk18on`)](https://www.bouncycastle.org/).

---

## Quick Start

1. Connect your phone to the router's LAN Wi-Fi (GL.iNet default: `192.168.8.1`; generic OpenWrt default: `192.168.1.1`) and ensure SSH is enabled on the router.
2. Open **WrtPower**, enter the router IP, SSH port (default `22`), username, and password, choose your **Shutdown Mode**, optionally check **"Encrypt & save credentials"**, and tap **Login** (verified via live SSH connection).
3. Once logged in, the main screen displays only **Reboot** and **Power Off**. You can also long-press the app icon for quick actions.

> **Security Note**: WrtPower is intended for trusted personal/home LAN use. SSH host key verification is disabled (`StrictHostKeyChecking=no`). Do not use it over untrusted public networks.

---

## Build & Deployment

For detailed environment setup, APK compilation, release signing, and installation instructions, see [DEPLOY_EN.md](DEPLOY_EN.md).

---

## Project Structure

```text
wrt-power/
├── app/
│   ├── build.gradle.kts                    # App module Gradle & dependency config
│   └── src/main/
│       ├── AndroidManifest.xml             # Permissions, Activity & shortcut declarations
│       ├── java/com/seclab/wrtpower/
│       │   ├── MainActivity.kt             # UI, login state & shortcut handling
│       │   ├── RouterSsh.kt                # SSH client & reboot/dual-mode shutdown logic
│       │   └── SecureStore.kt              # Android Keystore (AES-256-GCM) credential store
│       └── res/
│           ├── drawable/                   # Launcher foreground & shortcut vector icons
│           ├── layout/activity_main.xml    # Single-screen layout (login & control panels)
│           ├── mipmap-anydpi-v26/          # Adaptive launcher icon
│           ├── values/                     # Strings & colors
│           └── xml/shortcuts.xml           # Static launcher shortcuts
├── gradle/wrapper/                         # Gradle Wrapper
├── build.gradle.kts                        # Top-level Gradle config
├── settings.gradle.kts
├── gradle.properties
├── DEPLOY.md                               # Build & deployment guide (Chinese)
├── DEPLOY_EN.md                            # Build & deployment guide (English)
├── LICENSE                                 # MIT License
├── README.md                               # Documentation (Chinese)
└── README_EN.md                            # Documentation (English)
```

---

## License

Licensed under the [MIT License](LICENSE).

Copyright (c) 2026 LaoZ (SecLab)
