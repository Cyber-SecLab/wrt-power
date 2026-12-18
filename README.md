# WrtPower（路由器电源控制）

[English](README_EN.md) | 简体中文

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-green.svg)](app/build.gradle.kts)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0-purple.svg)](build.gradle.kts)

一款极简、轻量的 Android 应用，通过局域网 SSH 一键安全**重启**或**关闭** OpenWrt / GL.iNet 路由器及软路由，专为需要经常断电携带路由器的场景设计。

---

## 核心特性

- **一键重启 / 安全关机**：大按钮 + 二次弹窗确认，防止误触。
- **双关机模式，兼顾硬路由与软路由**：
  - **硬路由安全停机（默认，推荐）**：针对 GL.iNet / MediaTek Filogic 等设备执行普通 `poweroff` 会被看门狗或固件触发重启的问题，采用四步安全停机流程（停看门狗 → `sync` → `/overlay` 切只读 → `halt -f`），确保拔电零数据损伤。
  - **标准关机 (`poweroff`)**：适用于支持 ACPI / 硬件真断电的 x86 / ARM 软路由或标准 Linux 设备（`sync; /sbin/poweroff`）。
- **自定义 SSH 端口**：支持自定义 SSH 端口（默认 `22`），适配修改过默认端口的路由器。
- **桌面长按快捷方式**：长按桌面 App 图标即可直达「重启路由器」「关闭路由器」，支持拖出到桌面作为独立快捷方式。
- **硬件级加密保存凭据**：使用 Android Keystore 生成 **AES-256-GCM** 密钥（存储于手机 TEE/StrongBox 安全硬件中，不可导出），支持按需勾选「加密保存配置与密码」，关闭系统备份（`allowBackup=false`）。
- **零冗余权限**：仅申请 `INTERNET` 权限，无任何第三方统计或后台常驻服务。

---

## 设备兼容性

| 路由器类型 | 重启 | 关机 | 推荐关机模式 |
|---|---|---|---|
| **GL.iNet 3.x / 4.x 系列**（实测 **GL-MT3600BE** / GL 4.9.0） | ✅ | ✅ | 硬路由安全停机 |
| **通用 OpenWrt / ImmortalWrt 硬路由**（SquashFS + OverlayFS） | ✅ | ✅ | 硬路由安全停机 |
| **x86 / ARM 软路由**（OpenWrt ext4、iStoreOS、标准 Linux） | ✅ | ✅ | 标准关机 (`poweroff`) |
| **华硕梅林 / Padavan / DD-WRT**（需手动开启 SSH） | ⚠️ 多数支持 | ⚠️ 视 BusyBox 而定 | 按设备情况测试 |
| **普通家用原厂闭源路由器**（TP-Link、小米、华为、网件原厂等） | ❌ | ❌ | 原厂未开放 SSH，不支持 |

---

## 技术原理

### 1. 为什么硬路由不能直接用 `poweroff`？

在 GL-MT3600BE（MediaTek Filogic 平台）等硬路由上：
1. 硬件看门狗（`mtk-wdt`，30 秒超时）在系统停止后若未关闭，超时后会强制复位重启。
2. 底层固件（ARM Trusted Firmware / PSCI）没有真正的硬件断电电路，经过 `procd` 触发 `Power down` 后会回落为重启。

因此，**硬路由安全停机模式**实际运行的命令为：

```sh
ubus call system watchdog '{"magicclose":true}' >/dev/null 2>&1;
ubus call system watchdog '{"stop":true}' >/dev/null 2>&1;
sync; mount -o remount,ro /overlay >/dev/null 2>&1; sync; /sbin/halt -f
```

- 先通过 `ubus` 安全关闭硬件看门狗（若无看门狗则静默跳过）；
- 刷盘并将可写闪存分区 `/overlay` 重新挂载为只读（`ro`），避免拔电时损坏文件系统；
- 通过 `/sbin/halt -f` 绕过 `procd` 直接让内核停机。
- 停机后 WiFi 断开，硬件电源指示灯可能仍亮（因无软断电开关），此时即可放心拔电源；重新插电即可正常启动。

### 2. SSH 加密算法兼容

GL.iNet / OpenWrt 内置的 Dropbear SSH 默认协商 `ed25519` / `curve25519-sha256` / `chacha20-poly1305` 算法。由于 Android 系统默认 JCA Provider 不完整支持这些算法，项目引入了 [mwiede/jsch](https://github.com/mwiede/jsch) 与 [BouncyCastle (`bcprov-jdk18on`)](https://www.bouncycastle.org/) 以保证兼容性。

---

## 快速使用

1. 确保手机已连接目标路由器的局域网 WiFi（GL.iNet 默认 `192.168.8.1`，普通 OpenWrt 默认 `192.168.1.1`），且路由器已开启 SSH。
2. 打开 App，输入路由器 IP、SSH 端口（默认 `22`）、用户名与密码，选择对应的**关机模式**，按需勾选「加密保存配置与密码」，点击 **登录**（App 会通过 SSH 真实验证登录）。
3. 登录成功后界面仅保留 **重启路由器** 与 **关闭路由器** 两个按钮，也可长按桌面图标使用快捷方式。

> **安全提示**：本应用面向家庭/个人局域网直连场景，SSH 连接未校验主机指纹（`StrictHostKeyChecking=no`），请勿在不可信的公共网络环境中使用。

---

## 编译与部署

详细的环境配置、APK 编译、正式版签名及安装步骤请参阅：[DEPLOY.md](DEPLOY.md)。

---

## 目录结构

```text
wrt-power/
├── app/
│   ├── build.gradle.kts                    # 应用模块构建与依赖配置
│   └── src/main/
│       ├── AndroidManifest.xml             # 权限、Activity 与快捷方式声明
│       ├── java/com/seclab/wrtpower/
│       │   ├── MainActivity.kt             # 主界面、登录态管理与快捷方式入口
│       │   ├── RouterSsh.kt                # SSH 连接与重启/双模式关机命令执行
│       │   └── SecureStore.kt              # Android Keystore (AES-256-GCM) 加密存储
│       └── res/
│           ├── drawable/                   # 启动图标前景与快捷方式矢量图标
│           ├── layout/activity_main.xml    # 单页布局（登录面板 / 控制面板）
│           ├── mipmap-anydpi-v26/          # 自适应图标
│           ├── values/                     # 字符串与配色
│           └── xml/shortcuts.xml           # 桌面长按静态快捷方式配置
├── gradle/wrapper/                         # Gradle Wrapper
├── build.gradle.kts                        # 顶层 Gradle 配置
├── settings.gradle.kts
├── gradle.properties
├── DEPLOY.md                               # 编译与部署文档（中文）
├── DEPLOY_EN.md                            # 编译与部署文档（English）
├── LICENSE                                 # MIT 许可证
├── README.md                               # 项目说明（中文）
└── README_EN.md                            # 项目说明（English）
```

---

## 开源许可

本项目采用 [MIT License](LICENSE) 开源。

Copyright (c) 2026 LaoZ (SecLab)
