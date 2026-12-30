# 语音助手气泡（小奇）：哪些会屏蔽、哪些不会

## 一句话

**有代码**：`OverlayService.suppressVoiceTips()` 每秒把 `Settings.Global` 的 `sys.sgmw.statusbar_state` 置 0，用来压掉原厂桌面首页待机的「试试说…」小奇语音提示气泡。

但这段代码**只对“首页待机提示气泡”有效**；它不隐藏按语音键/唤醒词后的「正在听…」等语音引擎前台窗口。后者在旧方案里是另一套 Frida hook（`voice_hide_watch.sh` + `lyra_tips_eq100l_hook.js`），**本仓库没有包含**。

## 代码与前提

源码位置：`app/src/com/dsh/yunduo/overlay/OverlayService.java`

- `onCreate()` 里采样一次权限：`secureWriteGranted = checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == GRANTED`
- `loop()` 每轮调用 `suppressVoiceTips()`：
  - `secureWriteGranted == false` → **直接 return，什么也不做**
  - 否则读取 `Settings.Global sys.sgmw.statusbar_state`，非 0 就写 0
- 系统框架每次开机会把该值写回 1；应用在主循环里每秒检查并写回 0
- 原厂的语音引擎（`com.desay_svautomotive.voice_engine`）在首页 `TopDefault` 状态只有这个值为 1 才创建「试试说…」窗口

因此，**如果应用没有真正拿到 `WRITE_SECURE_SETTINGS`，悬浮条仍能显示（只要 SYSTEM_ALERT_WINDOW），但语音气泡不会被压掉**。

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

- APK 在 `/system/priv-app/YunduoOverlay/YunduoOverlay.apk`
- 白名单在 `/system/etc/permissions/privapp-permissions-dsh-yunduo.xml`（含 `WRITE_SECURE_SETTINGS`）
- 重启或重启 framework 后生效
- `pm grant com.dsh.yunduo.overlay android.permission.WRITE_SECURE_SETTINGS` 成功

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

## 如果 `sys.sgmw.statusbar_state=0` 了气泡还在

这通常不是上述设置代码的问题，而是**另一种语音窗口**：

- 按语音键/说唤醒词后出现的「正在听…」/语音对话前台窗口
- 这类窗口由 `voice_engine` 直接 `WindowManager.addView` 创建，不受 `sys.sgmw.statusbar_state` 控制
- 旧方案用 Frida hook `com.desay_svautomotive.voice_engine` 的 `WindowManagerImpl.addView` 整体压掉；需要 `voice_hide_watch.sh` + `lyra_tips_eq100l_hook.js` + frida 二进制
- 这些文件**没有放进本仓库**；`extras/systemui/hide_messagebox.js` 隐藏的是原厂**消息中心图标**，也不是语音气泡

所以，若车友说的是“按语音之后的那个窗”，当前仓库的应用代码确实没有覆盖；需要另补 Frida 语音 hook，或停用语音引擎。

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

如果第 2 步能出现“试试说…”、第 3 步能消失，但应用运行时值却停不住 0，就是权限/服务未重启的问题；如果在 0 的状态下仍有气泡，说明看到的是前台语音窗，不在本应用覆盖范围。
