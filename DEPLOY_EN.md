# Build & Deployment Guide (DEPLOY)

English | [简体中文](DEPLOY.md)

This guide explains how to build the **WrtPower** Android APK from source and install it onto an Android device.

---

## 1. Prerequisites

| Tool | Required / Recommended Version | Notes |
|---|---|---|
| JDK | **JDK 17** (e.g., Eclipse Temurin 17) | Required by AGP 8.7 / Gradle 8.10 |
| Android SDK | **Compile SDK 35**, Build-Tools 35.0.0 | Gradle Wrapper is included; no separate Gradle install needed |
| ADB (`platform-tools`) | Any recent version | Optional, for USB/wireless installation and logcat debugging |
| Target Device | **Android 8.0 (API 26)** or higher | Required for static shortcuts & Keystore AES-GCM |

---

## 2. Router Prerequisites

1. Ensure SSH is enabled on your router (default port `22`).
   - On GL.iNet routers, SSH is enabled by default with username `root` and the same password as the Admin Panel.
2. Make sure your phone is connected to the router's LAN Wi-Fi (GL.iNet default: `192.168.8.1`; OpenWrt default: `192.168.1.1`).
3. Optionally verify SSH connectivity from your computer first:
   ```bash
   ssh root@192.168.8.1 'uname -a'
   ```

---

## 3. Set Up the Build Environment

### Option A: Android Studio (Recommended)

1. Install [Android Studio](https://developer.android.com/studio).
2. Click **Open** and select the `wrt-power/` repository root.
3. Wait for Gradle sync to finish (required SDK components and dependencies will download automatically).
4. Go to **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

### Option B: Command-Line Build (Linux / macOS, Headless)

1. Install JDK 17 (via `mise`, `sdkman`, or your system package manager):
   ```bash
   java -version   # Should report 17.x
   ```
2. Install Android Command-line Tools and required SDK packages:
   ```bash
   export ANDROID_HOME="$HOME/Android/Sdk"
   yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --licenses
   "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" \
     "platforms;android-35" \
     "build-tools;35.0.0" \
     "platform-tools"
   ```
3. Create `local.properties` in the repository root (ignored by `.gitignore`):
   ```properties
   sdk.dir=/path/to/your/Android/Sdk
   ```

---

## 4. Build the APK

Run from the repository root (`wrt-power/`):

```bash
# Build Debug APK
./gradlew assembleDebug

# Build Release APK (signed with the debug key by default for easy self-installation)
./gradlew assembleRelease
```

Output locations:
- Debug: `app/build/outputs/apk/debug/app-debug.apk`
- Release: `app/build/outputs/apk/release/app-release.apk`

> **Tip**: Verify APK signature using Android Build-Tools:
> ```bash
> $ANDROID_HOME/build-tools/35.0.0/apksigner verify app/build/outputs/apk/release/app-release.apk
> ```

---

## 5. Configure Custom Release Signing (For Public Releases)

By default, `app/build.gradle.kts` signs `release` builds with the debug keystore so anyone can build and install immediately. Before publishing APKs to GitHub Releases, generate your own signing key:

1. Generate a keystore (**never commit `.jks` / `.keystore` files to Git**):
   ```bash
   keytool -genkeypair -v \
     -keystore release.jks \
     -alias wrtpower \
     -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Add `signingConfigs` inside `android { ... }` in `app/build.gradle.kts` (pass secrets via environment variables or an untracked `keystore.properties`):
   ```kotlin
   signingConfigs {
       create("release") {
           storeFile = file("../release.jks")
           storePassword = System.getenv("KEYSTORE_PASSWORD")
           keyAlias = "wrtpower"
           keyPassword = System.getenv("KEY_PASSWORD")
       }
   }
   buildTypes {
       release {
           isMinifyEnabled = false
           signingConfig = signingConfigs.getByName("release")
       }
   }
   ```
3. Run `./gradlew assembleRelease` to produce the signed Release APK.

---

## 6. Install on Android

### Option A: Install via ADB (USB Debugging)

1. Enable **Developer Options → USB Debugging** on your phone, connect via USB, and approve the debugging prompt.
2. Verify the connection and install:
   ```bash
   adb devices
   adb install -r app/build/outputs/apk/release/app-release.apk
   ```
3. View runtime logs if troubleshooting:
   ```bash
   adb logcat -v time AndroidRuntime:E System.err:W '*:S'
   ```

### Option B: Manual Sideload

1. Transfer `app-release.apk` to your phone.
2. Tap the APK in your file manager to install (allow "Install unknown apps" when prompted).

---

## 7. Publishing to GitHub

This directory is structured as a standalone Git repository (`.gitignore`, `LICENSE`, `README.md`, `README_EN.md`, `DEPLOY.md`, `DEPLOY_EN.md`):

```bash
cd wrt-power
git init
git branch -M main
git add .
git commit -m "feat: initial open-source release (v1.5)"
git remote add origin https://github.com/<your-username>/wrt-power.git
git push -u origin main
```

---

## 8. Troubleshooting & FAQ

- **Q: Installation fails with a signature mismatch error?**
  A: If you previously installed a build with a different package name or signing key, uninstall the old app first. Note that uninstalling clears Android Keystore credentials, so you will need to log in again.
- **Q: Gradle reports `SDK location not found`?**
  A: Verify that `ANDROID_HOME` is exported or that `local.properties` points to your valid Android SDK path.
- **Q: Can I use this with non-GL.iNet OpenWrt routers or x86/ARM soft routers?**
  A: Yes. You can configure custom IP addresses, SSH ports (default `22`), usernames, and switch between **Hardware Router Safe Halt** (for OpenWrt / GL.iNet hardware routers) and **Standard Poweroff** (`sync; /sbin/poweroff`, for x86 / ARM soft routers with ACPI power-off).
