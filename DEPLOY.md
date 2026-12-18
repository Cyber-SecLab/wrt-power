# 编译与部署文档 (DEPLOY)

[English](DEPLOY_EN.md) | 简体中文

本文档介绍如何从源码编译 **WrtPower** 的 Android APK，并将其部署安装到手机设备。

---

## 1. 环境要求

| 工具 | 最低/推荐版本 | 说明 |
|---|---|---|
| JDK | **JDK 17**（如 Eclipse Temurin 17） | AGP 8.7 / Gradle 8.10 必需 |
| Android SDK | **Compile SDK 35**、Build-Tools 35.0.0 | 项目自带 Gradle Wrapper，无需单独安装 Gradle |
| ADB (`platform-tools`) | 任意较新版本 | 可选，用于 USB / 无线直接安装和查看日志 |
| 手机系统 | **Android 8.0 (API 26)** 及以上 | 支持桌面静态快捷方式与 Keystore AES-GCM |

---

## 2. 路由器端前置检查

1. 确认路由器已开启 SSH 服务（端口 `22`）。
   - GL.iNet 路由器默认开启 SSH，用户名为 `root`，密码与 Web 管理后台密码一致。
2. 确认手机与路由器在同一局域网内，可通过路由器管理 IP 访问（GL.iNet 默认 `192.168.8.1`）。
3. 可在电脑终端先测试 SSH 连通性：
   ```bash
   ssh root@192.168.8.1 'uname -a'
   ```

---

## 3. 准备构建环境

### 方式 A：使用 Android Studio（推荐新手）

1. 安装 [Android Studio](https://developer.android.com/studio)。
2. 选择 **Open**，打开本仓库根目录（`wrt-power/`）。
3. 等待 Gradle 同步完成（会自动下载依赖与所需 SDK 组件）。
4. 菜单栏点击 **Build → Build Bundle(s) / APK(s) → Build APK(s)**。

### 方式 B：Linux / macOS 命令行构建（无 IDE）

1. 安装 JDK 17（例如使用 `mise`、`sdkman` 或系统包管理器）：
   ```bash
   java -version   # 确认输出为 17.x
   ```
2. 安装 Android Command-line Tools 并拉取 SDK 组件：
   ```bash
   export ANDROID_HOME="$HOME/Android/Sdk"
   yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --licenses
   "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" \
     "platforms;android-35" \
     "build-tools;35.0.0" \
     "platform-tools"
   ```
3. 在仓库根目录创建 `local.properties`（已在 `.gitignore` 中忽略，不会提交到 Git）：
   ```properties
   sdk.dir=/你的路径/Android/Sdk
   ```

---

## 4. 编译 APK

在仓库根目录（`wrt-power/`）下执行：

```bash
# 编译 Debug 版
./gradlew assembleDebug

# 编译 Release 版（默认使用 debug 签名方便自用安装）
./gradlew assembleRelease
```

编译产物位于：
- Debug：`app/build/outputs/apk/debug/app-debug.apk`
- Release：`app/build/outputs/apk/release/app-release.apk`

> **提示**：如需查看签名与包信息，可使用 Android Build-Tools：
> ```bash
> $ANDROID_HOME/build-tools/35.0.0/apksigner verify app/build/outputs/apk/release/app-release.apk
> ```

---

## 5. 配置正式 Release 签名（公开发布建议）

当前 `app/build.gradle.kts` 中 `release` 构建默认复用 `debug` 签名，方便个人直接编译安装。若要向 GitHub Releases 公开发布正式版 APK，建议生成独立签名密钥：

1. 生成 Keystore（**切勿提交到 Git 仓库**）：
   ```bash
   keytool -genkeypair -v \
     -keystore release.jks \
     -alias wrtpower \
     -keyalg RSA -keysize 2048 -validity 10000
   ```
2. 在 `app/build.gradle.kts` 的 `android { ... }` 中添加 `signingConfigs`（建议通过环境变量或未追踪的 `keystore.properties` 传入密码）：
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
3. 重新执行 `./gradlew assembleRelease` 即可输出正式签名的 APK。

---

## 6. 安装到手机

### 方式 A：通过 ADB（USB 调试）直接安装

1. 手机开启「开发者选项 → USB 调试」，用数据线连接电脑并在手机端点击「允许 USB 调试」。
2. 验证设备已连接并安装：
   ```bash
   adb devices
   adb install -r app/build/outputs/apk/release/app-release.apk
   ```
3. 排查运行日志（如遇问题）：
   ```bash
   adb logcat -v time AndroidRuntime:E System.err:W '*:S'
   ```

### 方式 B：手动传包安装

1. 将生成的 `app-release.apk` 复制到手机存储。
2. 在手机文件管理器中点击 APK 安装（首次需授权「允许安装未知来源应用」）。

---

## 7. 发布到 GitHub

本目录已整理为独立的 Git 仓库结构（含 `.gitignore`、`LICENSE`、`README.md`、`DEPLOY.md`），可直接初始化并推送：

```bash
cd wrt-power
git init
git branch -M main
git add .
git commit -m "feat: initial open-source release (v1.5)"
git remote add origin https://github.com/<你的用户名>/wrt-power.git
git push -u origin main
```

---

## 8. 常见问题

- **Q：覆盖安装时提示签名不一致？**
  A：若此前安装过不同包名或不同密钥签名的版本，请先卸载旧版再安装；注意卸载会清除 Android Keystore 中保存的加密凭据，需重新登录一次。
- **Q：构建时报错找不到 SDK？**
  A：检查 `ANDROID_HOME` 环境变量或项目根目录下的 `local.properties` 是否指向正确的 Android SDK 路径。
- **Q：非 GL.iNet 的普通 OpenWrt 或软路由能用吗？**
  A：可以。登录页支持自定义 IP、SSH 端口（默认 22）、用户名，以及切换「硬路由安全停机」（OpenWrt / GL.iNet 推荐）和「标准关机 poweroff」（适用于支持 ACPI 真断电的 x86 / ARM 软路由）。
