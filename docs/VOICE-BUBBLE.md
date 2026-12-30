# 语音助手气泡（小奇）：哪些会屏蔽、哪些不会

## 一句话

语音气泡有**两层**屏蔽：

1. **应用内** `OverlayService.suppressVoiceTips()`：每秒把 `Settings.Global` 的 `sys.sgmw.statusbar_state` 置 0，压掉首页待机的「试试说…」气泡（需要 `WRITE_SECURE_SETTINGS`）。
2. **可选 Frida 语音 hook**：旧车机上原本在用的 LINGFANS Lyra tips hook（已整理进本仓库 `extras/voice_hide/`），用 Frida 隐藏 `voice_engine` 的语音状态栏/波形/顶部对话等更广的语音 UI（需要 root + Frida 二进制）。

> 本车 2026-12-30 的实际状态是**两层都在**：`WRITE_SECURE_SETTINGS granted=true`、`secureWriteGranted=true`、`sys.sgmw.statusbar_state 1 -> 0`、`init.svc.dsh_voice_hide=running`、`debug.lf.lyra_tips_hook_state=installed`。  
> **云朵 EQ100 已验证；云海 v1.09 未实车测试。**

---

## 第一层：应用内 `suppressVoiceTips()`

源码位置：`app/src/com/dsh/yunduo/overlay/OverlayService.java`

- `onCreate()` 里采样一次权限：`secureWriteGranted = checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == GRANTED`
- `loop()` 每轮调用 `suppressVoiceTips()`：
  - `secureWriteGranted == false` → **直接 return，什么也不做**
  - 否则读取 `Settings.Global sys.sgmw.statusbar_state`，非 0 就写 0
- 系统框架每次开机会把该值写回 1；应用在主循环里每秒检查并写回 0
- 原厂语音引擎（`com.desay_svautomotive.voice_engine`）在首页 `TopDefault` 状态只有这个值为 1 才创建「试试说…」窗口

因此，**如果应用没有真正拿到 `WRITE_SECURE_SETTINGS`，悬浮条仍能显示（只要 SYSTEM_ALERT_WINDOW），但语音气泡不会被压掉**。

## 第二层：可选 Frida 语音 hook（`extras/voice_hide/`）

文件：

- `extras/voice_hide/lyra_tips_eq100l_hook.js`（499,591 B；已带 frida-java-bridge；LINGFANS 标识；来自作者车机 `/data/local/dsh`）
- `extras/voice_hide/dsh_voice_hide_watch.sh` + `dsh_voice_hide.rc`
- 安装/验证/卸载与来源说明：[extras/voice_hide/README.md](../extras/voice_hide/README.md)

它 hook `com.desay_svautomotive.voice_engine` 的 `StatusBarWindowManager`（`showStatusBarWindow` / `showVoiceWave` / `windowAddView` 等）和 `WindowManagerImpl.addView`，隐藏语音状态栏窗口/波形/顶部对话等。

- 需要 root、可写 `/system`、以及一个 Frida 二进制放在 `/data/local/dsh/frida-lingfans`（**二进制不随仓库提供**）
- 本车检查：`init.svc.dsh_voice_hide=running`、hook state `installed`、pid 1871 与 voice_engine 一致、日志有 `status_fields_hidden count=1`
- 它**不是** `sys.sgmw.statusbar_state` 的替代品；是更广的一层。首页待机气泡仍应先修好第一层权限。
- **版权/来源**：脚本内标识 `LINGFANS_LYRA_TIPS_EQ100L_HOOK`，不是本仓库原创；仅作同车型个人研究/备份。详见 [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md)。

注意：`extras/systemui/hide_messagebox.js` 隐藏的是**原厂消息中心图标**，不是语音气泡。

---

## 车友反馈“气泡还在”时先查什么

### 1. 看应用日志里的权限状态

```sh
adb logcat -d -s DSH_YUNDUO | grep -E 'secureWriteGranted|statusbar_state'
```

- 期望看到：`secureWriteGranted=true`
- 若看到 `secureWriteGranted=false`：继续查第 2、3 步

### 2. 看设置值是否被写成 0

```sh
adb shell settings get global sys.sgmw.statusbar_state
```

- 应用运行时应为 `0`
- 若为 `1`：应用没写成功（权限问题），或服务没在跑
- 可先手动验证（root）：

```sh
adb shell su -c 'settings put global sys.sgmw.statusbar_state 0'
```

  等几秒看“试试说…”气泡是否消失；随后重启服务/车机，看应用是否能自己保持为 0。

### 3. 确认真的按系统特权应用安装 + 白名单

必须同时满足：

- APK 在 `/system/priv-app/YunduoOverlay/YunduoOverlay.apk`（或以 system app 的更新包形式存在，`PRIVILEGED` + `UPDATED_SYSTEM_APP`）
- 白名单在 `/system/etc/permissions/privapp-permissions-dsh-yunduo.xml`（含 `WRITE_SECURE_SETTINGS`）
- 重启或重启 framework 后生效
- `pm grant com.dsh.yunduo.overlay android.permission.WRITE_SECURE_SETTINGS` 成功
- 本车正常态示例：`flags=[ SYSTEM DEBUGGABLE ... UPDATED_SYSTEM_APP ]`、`privateFlags=[ ... PRIVILEGED ]`、`WRITE_SECURE_SETTINGS: granted=true`

如果只是普通 `adb install` 再 `appops set SYSTEM_ALERT_WINDOW allow`，**悬浮条能显示但语音气泡压不掉**——这是最常见的原因。  
如果 `pm grant` 报“not a changeable permission”或类似错误，基本说明没有按 privapp 方式安装/白名单未生效。

### 4. 权限/安装改完后要重启服务

`secureWriteGranted` 只在 `OverlayService.onCreate()` 采样一次；之后才 grant 权限不会立刻生效：

```sh
adb shell am force-stop com.dsh.yunduo.overlay
adb shell am startservice -n com.dsh.yunduo.overlay/.OverlayService
# 或者直接 adb reboot
```

然后再看第 1、2 步。

### 5. 设置值已经是 0，但“正在听…”/语音框还在 → 装 Frida hook

如果 `sys.sgmw.statusbar_state=0`、`secureWriteGranted=true`，但按语音键/唤醒词后仍有「正在听…」/语音状态栏/波形：

- 这是 `voice_engine` 的前台语音 UI，不受 `sys.sgmw.statusbar_state` 控制
- 需要 `extras/voice_hide/` 的 Frida hook + watcher（见 [extras/voice_hide/README.md](../extras/voice_hide/README.md)）
- 安装后验证：

```sh
adb shell getprop init.svc.dsh_voice_hide         # running
adb shell getprop debug.lf.lyra_tips_hook_state   # installed
adb shell tail -20 /data/local/dsh/voice_hide_watch.log
```

## 手动复现/验证建议

```sh
# 1) 记录当前值
adb shell settings get global sys.sgmw.statusbar_state

# 2) 设为 1，观察首页待机语音气泡是否出现（用于确认对应关系）
adb shell su -c 'settings put global sys.sgmw.statusbar_state 1'

# 3) 设为 0，观察气泡是否消失
adb shell su -c 'settings put global sys.sgmw.statusbar_state 0'

# 4) 确认应用运行时会自动写回 0
adb shell settings get global sys.sgmw.statusbar_state
```

如果第 2 步能出现“试试说…”、第 3 步能消失，但应用运行时值却停不住 0，就是权限/服务未重启的问题；如果在 0 的状态下仍有气泡，说明看到的是前台语音窗，需要 `extras/voice_hide/` 的 Frida hook 或停用语音引擎。
