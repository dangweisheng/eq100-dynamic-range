# 语音窗口 Frida hook（可选，补「正在听…」等语音气泡）

这是作者宝骏云朵 EQ100 车机上原本在用的 **LINGFANS Lyra tips hook**，用于隐藏 `com.desay_svautomotive.voice_engine` 的语音状态栏窗口、语音波形/顶部对话等 UI 窗口。

**它不是本仓库原创**：脚本来自作者车机 `/data/local/dsh/lyra_tips_eq100l_hook.js`（内部标识 `LINGFANS_LYRA_TIPS_EQ100L_HOOK`），原样整理保存，供同车型车主个人研究/备份。来源不明或权利人不希望公开时请联系删除。

## 两层语音气泡屏蔽

| 层 | 做法 | 覆盖范围 | 前提 |
|---|---|---|---|
| 应用内 `OverlayService.suppressVoiceTips()` | `Settings.Global sys.sgmw.statusbar_state=0` | 首页待机「试试说…」气泡 | 应用有 `WRITE_SECURE_SETTINGS`（系统特权安装） |
| 本目录 LINGFANS Frida hook | hook voice_engine 的 `StatusBarWindowManager` / `WindowManagerImpl` | 语音状态栏窗口、波形、顶部对话/“正在听…”等更广的语音 UI | root + 可运行 Frida + 本 hook |

- 两层可以叠加；**本车（云朵 EQ100，2026-12-30 检查）两层都在运行**：
  - `WRITE_SECURE_SETTINGS: granted=true`、`secureWriteGranted=true`，日志 `sys.sgmw.statusbar_state 1 -> 0 (voice tip hidden)`
  - `init.svc.dsh_voice_hide=running`、`getprop debug.lf.lyra_tips_hook_state=installed`、hook pid 与 voice_engine 的 pid 一致（1871）
  - watcher 日志有 `hook_installed` 和 `status_fields_hidden`
- 如果车友只看到“首页待机气泡还在”：先查权限/`statusbar_state`（见 [docs/VOICE-BUBBLE.md](../../docs/VOICE-BUBBLE.md)）。
- 如果设置值已经是 0、但仍看到「正在听…」/语音状态栏/波形：需要这一层 Frida hook。
- **本目录只验证过云朵 EQ100 当前系统；云海 v1.09 未实车测试。**

## 文件

| 文件 | 用途 |
|---|---|
| `lyra_tips_eq100l_hook.js` | 已带 frida-java-bridge 的完整 hook（499,591 B，14,079 行；SHA256 `6561db3aaafa3ee0b7204062dbfa691db15a7806f792b3ddeb63a4015c2032be`） |
| `dsh_voice_hide_watch.sh` | root watcher；每 2 秒检查 `voice_engine`，有 PID 或 Frida 不在时重新注入 |
| `dsh_voice_hide.rc` | init 服务定义（`/system/etc/init/`） |

> 原文件是 CRLF 换行（499,591 B）；仓库用 `.gitattributes` 禁止转换，Git blob SHA256 与上表一致。  
> **GitHub 的 Raw 下载**可能会把 CRLF 转 LF（485,512 B，SHA256 `b2ab0b52bbb83073b9fa3c9905d8ebdfb888e314719b158af664c422465f8a90`）；要校验车机原字节请用 `git clone` 或 GitHub API blob。

hook 里具体做了什么（从源码看）：

- hook `StatusBarWindowManager`：`showStatusBarWindow`、`showVoiceWave`、`windowAddView`、`clearWindow`、`setCurrentStatus`、`updateStatus` 等，隐藏 status bar 字段/列表和语音窗口
- hook `WindowManagerImpl.addView` / `updateViewLayout`，对匹配的 Lyra/voice_engine 窗口做隐藏/移除
- 通过 `debug.lf.lyra_tips_hook_state` 等属性发布运行状态

它不是 `sys.sgmw.statusbar_state` 的替代品；是更激进的一层语音 UI 隐藏。

## 依赖（不随仓库提供）

- **arm64 Frida 二进制**：作者放在 `/data/local/dsh/frida-lingfans`（本仓库不带）
- 需要一个与 hook 兼容的 Frida 版本；脚本已 bridge 过，直接由 Frida 运行即可
- 另一个 `/data/local/dsh/frida-sysui`（SystemUI 隐藏消息图标脚本用）是独立进程名，别混用；本 watcher 通过 `pidof frida-lingfans` 检查
- root + 可写 `/system`

## 安装（root）

把本目录文件按下面放（`<file>` 为你实际 adb push 的位置）：

```sh
# 1) Frida 二进制（自行准备，仓库不带）
#    /data/local/dsh/frida-lingfans  （chmod 755）
#    文件名就是进程名；如果你想改名，watcher 里的 FRIDA= 和 pidof frida-lingfans 要同步改

# 2) hook 脚本
cp /data/local/tmp/lyra_tips_eq100l_hook.js /data/local/dsh/lyra_tips_eq100l_hook.js
chmod 644 /data/local/dsh/lyra_tips_eq100l_hook.js

# 3) watcher + rc
cp /data/local/tmp/dsh_voice_hide_watch.sh /system/etc/dsh_voice_hide_watch.sh
cp /data/local/tmp/dsh_voice_hide.rc /system/etc/init/dsh_voice_hide.rc
chmod 755 /system/etc/dsh_voice_hide_watch.sh
chmod 644 /system/etc/init/dsh_voice_hide.rc
restorecon -R /system/etc/init/dsh_voice_hide.rc /system/etc/dsh_voice_hide_watch.sh

# 4) 重启车机，或手动启动
setprop ctl.start dsh_voice_hide
```

> 本车当前状态：`dsh_voice_hide` 与 `dsh_sysui_hide`、`dsh_battery_tap`、`dsh_theme_watch` 同时 running；`frida-lingfans` 给本 hook，`frida-sysui` 给 SystemUI 隐藏消息图标。

## 验证

```sh
adb shell getprop init.svc.dsh_voice_hide          # 期望 running
adb shell getprop debug.lf.lyra_tips_hook_state    # 期望 installed
adb shell cat /data/local/dsh/voice_engine_hooked_pid
adb shell tail -20 /data/local/dsh/voice_hide_watch.log
```

日志里应能看到：

- `hook_installed class=...`
- `hooks_installed version=lyra_tips_eq100l_hook@... mode=eq100l`
- `status_fields_hidden count=1` 等

如果日志一直空或 `dsh_voice_hide` 没起来：检查 Frida 二进制路径/可执行、`/data/local/dsh` 权限、`/system` 是否可写、rc 是否 `restorecon`。

## 停用 / 卸载

```sh
setprop ctl.stop dsh_voice_hide
rm -f /system/etc/init/dsh_voice_hide.rc /system/etc/dsh_voice_hide_watch.sh
# 可选：rm /data/local/dsh/lyra_tips_eq100l_hook.js
adb reboot
```

已注入 Frida 的隐藏改动是运行时生效的；重启（或重启 voice_engine）后恢复原厂行为。

## 说明

- **只在云朵 EQ100 当前版本上验证过**（2026-12-30 检查时 hook 状态 installed、pid 1871、日志有 status_fields_hidden）；不同系统版本/车型可能 UI 类名变化而失效
- 本 hook 会隐藏语音状态栏字段/波形等，可能让原厂部分语音 UI 完全不见；这正是旧方案为让顶栏干净的效果。请自行判断是否需要
- 原厂固件/语音引擎的版权归原厂/供应商所有；本 hook 仅作个人研究记录，请勿商用或二次分发
