# 安装与回退（车机侧）

> **这不是刷仪表固件。** 本项目的安装对象是车机 Android 9 的 `/system` 特权应用 + root 配套脚本。  
> 需要 root 与可写 `/system`；请在驻车时操作；做好恢复方案。它不是官方方案，风险自负。

以下 `<ADB>` 表示你的 adb 可执行文件，`<CAR>` 表示车机 adb 地址（例如 `192.168.x.x:5557`）。命令只是示例，**请按你车机的 root 方式调整**（有的车机支持 `su -c`，有的要 `su 0 sh -c` 或先输入密码；请先确认 `id` 为 uid=0）。

## 已测试环境

- 宝骏云朵 EQ100，车机 Android 9 / API 28（`spm8666p2_64_car`）
- 屏幕 1920×1080，density 160；左分屏 x=640；原厂桌面 `com.sgmw.lingos.eq100.launcher`
- 当前预编译：`app/prebuilt/YunduoOverlay-v0.6.28-settings-avg.apk`（versionCode 34 / 0.6.28-settings-avg；旧版 v0.6.27 仍保留）
- 只读属性依赖：见 `docs/DATA-SOURCES.md`

## 准备

```sh
# 先确认设备与 root
adb -s <CAR> shell getprop ro.build.version.release
adb -s <CAR> shell su -c id          # 应输出 uid=0；不适用就用你车机的 root 方式
```

需要 root 能读写 `/system`（有些系统要 `mount -o rw,remount /`，有些是 `/system`）。如果 `/system` 是 read-only 且无法 remount，本方案不适用。

## A. 安装系统特权 APK（必做）

1. 把文件和权限白名单推到临时目录：

```sh
adb -s <CAR> push app/prebuilt/YunduoOverlay-v0.6.28-settings-avg.apk /data/local/tmp/YunduoOverlay.apk
adb -s <CAR> push app/system/privapp-permissions-dsh-yunduo.xml /data/local/tmp/privapp-permissions-dsh-yunduo.xml
```

2. 放进 `/system/priv-app` 并授权（用你车机的 root shell）：

```sh
# 示例：在车机 root shell 中执行
mount -o rw,remount / 2>/dev/null || mount -o rw,remount /system
mkdir -p /system/priv-app/YunduoOverlay
cp /data/local/tmp/YunduoOverlay.apk /system/priv-app/YunduoOverlay/YunduoOverlay.apk
cp /data/local/tmp/privapp-permissions-dsh-yunduo.xml /system/etc/permissions/privapp-permissions-dsh-yunduo.xml
chmod 755 /system/priv-app/YunduoOverlay
chmod 644 /system/priv-app/YunduoOverlay/YunduoOverlay.apk
chmod 644 /system/etc/permissions/privapp-permissions-dsh-yunduo.xml
restorecon -R /system/priv-app/YunduoOverlay
restorecon /system/etc/permissions/privapp-permissions-dsh-yunduo.xml
```

3. 重启 Android framework 或直接重启车机（推荐 `adb reboot`，更干净）：

```sh
adb -s <CAR> shell su -c 'stop; start'   # 或 adb reboot
```

> 重启 framework 会短暂断开画面/SYSTEMUI；如不确定用 `adb reboot`。

4. 授权并启动：

```sh
adb -s <CAR> shell appops set com.dsh.yunduo.overlay SYSTEM_ALERT_WINDOW allow
adb -s <CAR> shell pm grant com.dsh.yunduo.overlay android.permission.WRITE_SECURE_SETTINGS
adb -s <CAR> shell am startservice -n com.dsh.yunduo.overlay/.OverlayService
# 或打开一次应用界面：
adb -s <CAR> shell am start -n com.dsh.yunduo.overlay/.MainActivity
```

5. 确认：

```sh
adb -s <CAR> shell dumpsys window windows | grep -E 'com\.dsh\.yunduo\.overlay|mFrame='
adb -s <CAR> logcat -d -s DSH_YUNDUO | tail -30
```

应看到 overlay 窗口 `[205,29][640,69]`（或相近）与 `palette initial`、`display:` 日志。  
若显示 `正在读取原车数据 …` 或没有数据，先检查 `privapp` 权限、`appops` 和 vendor 属性是否可用。

## B. 安装可选配套脚本（推荐/按需）

不装配套脚本时：**能显示顶栏（黑字/基础排版）**，但点电池图标不会有卡片、字色不会自动跟随、消息图标可能重叠；**且百公里电耗会回退旧的 50km 自算**（不是车机设置里的值）。详见 [COMPANION-SCRIPTS.md](COMPANION-SCRIPTS.md)。

**取车机设置里的百公里电耗（v0.6.28 主基线）**：必须安装 `extras/energy_watch.sh` + `extras/dsh_energy_watch.rc`。它读设置 App 的 `energycenter` DB 的近20km 平均电耗，写 `Settings.Global dsh_energy_avg_kwh100`；不装/读不到就回退 50km。

最简路径（全部拷到 `/system`、重启）：

```sh
# 在车机 root shell 中（路径以你实际 adb push 位置为准）
cp /data/local/tmp/dsh_energy_watch.sh /system/etc/dsh_energy_watch.sh
cp /data/local/tmp/dsh_energy_watch.rc /system/etc/init/dsh_energy_watch.rc
cp /data/local/tmp/dsh_battery_tap.sh /system/etc/dsh_battery_tap.sh
cp /data/local/tmp/dsh_battery_tap.rc /system/etc/init/dsh_battery_tap.rc
# theme_watch / boot_autostart 同理（见 COMPANION-SCRIPTS.md）
chmod 755 /system/etc/dsh_energy_watch.sh /system/etc/dsh_battery_tap.sh /system/etc/dsh_theme_watch.sh
chmod 644 /system/etc/init/dsh_energy_watch.rc /system/etc/init/dsh_battery_tap.rc /system/etc/init/dsh_theme_watch.rc
restorecon -R /system/etc/init /system/etc/dsh_energy_watch.sh /system/etc/dsh_battery_tap.sh /system/etc/dsh_theme_watch.sh
```

重启后确认 `getprop init.svc.dsh_energy_watch`、`getprop init.svc.dsh_battery_tap` 为 `running`，`settings get global dsh_energy_avg_kwh100` 有数值，日志在 `/data/local/dsh/*.log`。`energy_watch` 改动后需要重启车机让 init 加载新 rc（或你已经使用 `stop/start` 重启 framework 并确认服务已加载）。

**C2e 排版所需**：`extras/systemui/` 的隐藏原消息图标脚本（见 `extras/systemui/README.md`）。它还需要 Frida 二进制与 Java bridge，本仓库未包含。安装后原消息中心图标隐藏，并发布真实顶栏字色（`dsh_topbar_text_white`）。

## C. 构建自己的 APK（可选）

需要 JDK 17+（javac/keytool）、Android SDK build-tools（aapt2/d8/zipalign/apksigner）、`android.jar`（API 28 或更高平台，项目 target 28）、Python 3。完整版本、安装与实测记录见 [BUILD-TOOLS.md](BUILD-TOOLS.md)；SDK 组件清单位于仓库根 `android-sdk-packages.txt`。  
`app/build.ps1` 的默认值读取 `JAVA_HOME` / `ANDROID_HOME` / `PYTHON`；也可显式传参：

```powershell
powershell -ExecutionPolicy Bypass -File .\app\build.ps1 `
  -Jdk      'C:\path\to\jdk-17' `
  -BuildTools 'C:\path\to\android-sdk\build-tools\35.0.0' `
  -AndroidJar 'C:\path\to\android-sdk\platforms\android-36\android.jar' `
  -Keystore 'C:\path\to\local-release.jks'
```

- 脚本会生成/使用本地 keystore；不要把 `*.jks` 提交到公开仓库
- 作者实测构建：JDK 17 + Android build-tools 35.0.0 + android-36 的 `android.jar`（target 仍为 28）→ 成功产出 v0.6.27/code33 与 v0.6.28/code34 APK；你的 SDK 版本不同也可以，只需提供可用的 aapt2/d8/apksigner 与 android.jar
- `app/prebuilt` 的 APK 使用作者本地开发签名；用你自己的 key 重新签名的 APK **签名不同**，覆盖安装会失败：先卸载旧 APK 再装（或保持同 key）
- 本次构建只用于生成/验证 APK；不要用它自动改写 `/system`

## D. 更新

- 同一签名的更新 APK：可 `adb install -r app/prebuilt/...apk`（保持系统特权应用位置和权限通常还在；不放心就重复第 A 步 push 到 `/system/priv-app`）
- 改了源码重新构建 → 新签名不同：先卸载旧包（或覆盖 `/system/priv-app` 下文件 + 重启）
- 更新后建议 `adb reboot` 再确认

## 卸载 / 还原

1. 停止并移除系统分区文件（用 root）：

```sh
rm -rf /system/priv-app/YunduoOverlay
rm -f /system/etc/permissions/privapp-permissions-dsh-yunduo.xml
# 如装了配套脚本，也移除它们：
rm -f /system/etc/init/dsh_energy_watch.rc /system/etc/init/dsh_battery_tap.rc /system/etc/init/dsh_theme_watch.rc
rm -f /system/etc/init/dsh_boot_autostart.rc /system/etc/init/dsh_sysui_hide.rc
rm -f /system/etc/dsh_energy_watch.sh /system/etc/dsh_battery_tap.sh /system/etc/dsh_theme_watch.sh
rm -f /system/etc/dsh_boot_autostart.sh /system/etc/dsh_sysui_hide_watch.sh
rm -rf /data/local/dsh        # 脚本日志/临时状态；也可以保留
adb shell settings delete global dsh_energy_avg_kwh100   # 可选：清掉设置平均电耗缓存
adb reboot
```

2. 应用数据区（`/data/user/0/com.dsh.yunduo.overlay`）会随包卸载/清理；如需恢复原厂语音提示，重启后系统会把 `sys.sgmw.statusbar_state` 重置，或执行：

```sh
adb shell su -c 'settings put global sys.sgmw.statusbar_state 1'
```

3. **其他都不改**：CAR 属性写入未发生；原有桌面、主题数据库、原厂应用不会随本项目卸载而改变。  
4. 如安装过 `hide_messagebox.js`，移除 watcher 后重启 SystemUI/车机即可恢复原消息中心图标；它没有改 APK。

## 常见问题

| 现象 | 先查 |
|---|---|
| 顶栏不显示 / 显示“正在读取原车数据…” | 是否真的作为 `/system/priv-app` 安装、白名单 XML 是否在 `/system/etc/permissions`、`appops` 是否 allow、`logcat -s DSH_YUNDUO` |
| 数字不更新 | 车机是否在分屏/桌面；CarService 是否连接；vendor 属性是否允许读取 |
| 点电池图标没反应 | 是否装了 `extras/battery_tap.sh` + `dsh_battery_tap.rc`；`/dev/input/event2` 是否存在；热区是否还是 198–260 / 22–68 |
| 字色不对 | 是否装了 theme watcher 或 Frida hide 脚本；`settings get global dsh_topbar_text_white` / `dsh_theme_statusbar_dark` |
| 百公里电耗还是旧值/不准（如 7.1） | 查 `settings get global dsh_energy_avg_kwh100`；查 `getprop init.svc.dsh_energy_watch` 是否 running、`tail /data/local/dsh/energy_watch.log`。没装 helper、DB 路径不对/没数据会回退 50km；日志 `baseline ...[50km-fallback]`。车机设置「能量中心」显示值应对应 `dsh_energy_avg_kwh100`（近20km 平均，2 位小数） |
| 改设置后电耗没变 | helper 每 2 秒轮询，设置页的 `平均电耗`来自 `energycenter` DB 的 `Point` 最新记录；确保 `dsh_energy_watch` running、DB 有更新 |
| 原消息图标与顶栏重叠 | C2e 需要 `extras/systemui/hide_messagebox.js`（见其 README） |
| 语音助手“试试说…”气泡还在 | 应用必须有 `WRITE_SECURE_SETTINGS`（`secureWriteGranted=true`），并每秒把 `sys.sgmw.statusbar_state` 写成 0；若只有普通安装 + overlay 权限，悬浮条能显示但气泡压不掉。详见 [VOICE-BUBBLE.md](VOICE-BUBBLE.md) |
| 按语音键/唤醒词后“正在听…”还在 | 这是语音引擎前台窗口，不在 `suppressVoiceTips()` 覆盖范围；需要 `extras/voice_hide/` 的 Frida 语音 hook（仓库已附旧 LINGFANS hook；需 root + Frida 二进制）。详见 [VOICE-BUBBLE.md](VOICE-BUBBLE.md) 与 [extras/voice_hide/README.md](../extras/voice_hide/README.md) |
| 开机不自启 | BootReceiver 是否被系统阻止；apk 是否真的是特权应用；可手动启动测试 |

## 警告

- 本仓库的操作说明是个人研究记录，不是厂商维修手册。修改 `/system`、init 服务、SystemUI 附挂脚本都有可能导致无法进系统/黑屏/功能异常；请自行备份并准备恢复。
- **仪表**相关的固件/eMMC 内容不在本仓库，也不要用本仓库的脚本去写仪表。
