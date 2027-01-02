# 构建工具

本页只列**构建 APK** 需要什么；车机安装/回退见 [INSTALL.md](INSTALL.md)，应用原理见 [ALGORITHM.md](ALGORITHM.md)。

## 最短清单（构建 APK）

不需要 Android Studio / Gradle / NDK。`app/build.ps1` 直接调用 Android 命令行工具。

| 用途 | 工具 | 实测版本 |
|---|---|---|
| Java 编译 / 签名 | **JDK 17+**（`javac`、`keytool`） | Temurin OpenJDK 17.0.21+9 |
| Android 构建工具 | **build-tools**：`aapt2`、`d8`、`zipalign`、`apksigner` | 35.0.0 |
| Android 平台库 | `platforms/android-*/android.jar`（API 28+；target 28） | android-36 的 `android.jar` |
| 运行构建脚本 | Windows PowerShell（`powershell.exe`）或 PowerShell 7 | Windows PowerShell 实测 |
| 打包 dex 的小步骤 | **Python 3**（只做 append zip） | 3.12.14 |
| 本地签名 | `keytool` 自动生成本地 keystore | 由 `app/build.ps1` 生成 |

`app/build.ps1` 的默认值读取 `JAVA_HOME` / `ANDROID_HOME` / `PYTHON`，也可显式传参。构建会通过 `aapt2 link → javac → d8 → zip → zipalign → apksigner` 产出 APK。

## 安装工具

1. **JDK 17**：例如 [Eclipse Temurin](https://adoptium.net/)。
2. **Android SDK 命令行工具**：从 [Android 开发者命令行工具](https://developer.android.com/studio#command-line-tools-only)下载；先接受许可，再装本仓库的 SDK 组件：
   ```sh
   sdkmanager --licenses
   sdkmanager --package_file=android-sdk-packages.txt
   ```
   `android-sdk-packages.txt` 在仓库根目录：`platforms;android-36`、`build-tools;35.0.0`、`platform-tools`。
3. **Python 3**：只用标准库；无需 pip 包。
4. **PowerShell**：Windows 自带即可（本项目实测用 Windows PowerShell 跑 `app/build.ps1`）。

## 构建命令（实测可用）

```powershell
powershell -ExecutionPolicy Bypass -File .\app\build.ps1 `
  -Jdk 'C:\path\to\jdk-17' `
  -BuildTools 'C:\path\to\android-sdk\build-tools\35.0.0' `
  -AndroidJar 'C:\path\to\android-sdk\platforms\android-36\android.jar' `
  -Keystore 'C:\path\to\local-release.jks'
```

- 不传 `-Keystore` 时会在 `app/` 下生成本地 `dev-release.jks`（已被 `.gitignore` 排除）
- 也可以在环境变量里指定 `JAVA_HOME`、`ANDROID_BUILD_TOOLS`、`ANDROID_JAR`、`PYTHON` 后直接运行
- 更详细说明见 [INSTALL.md 的构建章节](INSTALL.md#c-构建自己的-apk可选) 与 `app/build.ps1` 文件头

**本机实测**：Python 3.12.14 + OpenJDK 17.0.21+9 + build-tools 35.0.0 + android-36 `android.jar` → 2026-12-30 产出 v0.6.27 / code33；2027-01-02 同一套工具链产出 **v0.6.28 / code34** APK（用原 keystore 签名）。

## 可选 / 运行时工具

| 用途 | 工具 |
|---|---|
| 安装到车机 | `adb`（Android platform-tools）；需要车机 root/可写 `/system` |
| 配套脚本 | POSIX `sh` 即可，无需编译（root 脚本见 [COMPANION-SCRIPTS.md](COMPANION-SCRIPTS.md)） |
| `extras/systemui/hide_messagebox.js` | Node.js + `frida-compile` 打包、Frida 17 Java bridge、Frida 二进制；详见 `extras/systemui/README.md` |
| `extras/voice_hide/lyra_tips_eq100l_hook.js` | 已桥接好，无需再编译；运行时需 Frida 二进制 `/data/local/dsh/frida-lingfans`（仓库不带） |

**这些可选/运行时工具都不影响 APK 构建**。

## 为什么不把工具二进制提交到仓库？

工具都属于第三方，且多为**大体积、平台/架构绑定**的完整发行包：

- **Android SDK / build-tools / android.jar**：受 Android SDK 许可协议约束（`sdkmanager` 需要接受许可），不是可以简单随源码再分发的“无版权”文件
- **JDK**：OpenJDK 有 GPLv2 + Classpath Exception 等许可；二进制很大，且不同平台要不同包
- **Zig / Node.js / Python / PowerShell**：各有自己的开源许可与发行包（如 MIT / PSF / GPL 等），体积也大
- 直接把工具提交进 git 会：仓库膨胀、旧版本安全更新困难、跨平台不适用、还要逐项附许可证/声明

因此本仓库**只提交自己写的构建脚本、源码和“工具配置清单”**（`android-sdk-packages.txt` 等），不提交工具二进制。  
如果你需要一个“自带工具”的离线包，更合适的是放到 **GitHub Releases / 独立产物** 并在包内附各自许可证，或用 CI 从官方源下载后构建；不建议塞进 git 历史。

## 版本更新提示

- 本机实测组合见上；其他 JDK17/18、build-tools、android-28+ 平台一般也能用，但请以 `app/build.ps1` 的报错为准
- 升级 Android SDK build-tools/android.jar 后，重新检查 `aapt2 link` 是否仍能正常解析 28 的 manifest/资源
- 本仓库不承诺构建工具向后兼容；版本变化导致的问题请注明你使用的具体版本
