# 配套 root 脚本

本体 APK 不依赖 root；但以下配套件提供了完整体验。全部都是可单独移除的 `/system` 脚本/init 服务，不修改车辆固件。

**v0.6.28 起，百公里电耗/续航主基线取车机设置的平均电耗**：要使用设置值，`energy_watch.sh` 是必需的；未装/读取失败会回退 50km 自算。

| 组件 | 仓库文件 | 作用 | 是否必需 |
|---|---|---|---|
| **车机设置平均电耗** | `extras/energy_watch.sh` + `extras/dsh_energy_watch.rc` | 读设置 App 的 `energycenter` DB（`Point` 近20km 平均，`avg(y)`），写 `Settings.Global dsh_energy_avg_kwh100` | **要取设置里的百公里电耗就必须**；否则回退 50km |
| 电池图标点击 | `extras/battery_tap.sh` + `extras/dsh_battery_tap.rc` | 读 evdev 触摸，点中动力电池图标时发 `TOGGLE_ENERGY` 打开/关闭能量卡片 | 要弹出卡片就必需 |
| 主题监听 | `extras/theme_watch.sh` + `extras/dsh_theme_watch.rc` | 查主题库的 `statusBarDarkMode`，写 `Settings.Global dsh_theme_statusbar_dark`，供顶栏字色回退 | 建议；若只靠 Frida 也可 |
| 隐藏原消息图标 + 顶栏色 | `extras/systemui/hide_messagebox.js` + `dsh_sysui_hide_watch.sh` + `dsh_sysui_hide.rc` | 在 SystemUI 中隐藏原消息中心图标（GONE），并发布真实时钟字色 `dsh_topbar_text_white`；**不动搜索和头像** | **C2e 需要**（否则原消息图标可能和顶栏重叠） |
| 自动分屏 | `extras/boot_autostart.sh` + `extras/dsh_boot_autostart.rc` | 冷启动等 30s / 休眠唤醒后自动进分屏，打开左辅助行车 + 右导航 | 可选，与续航无关 |
| 语音窗口隐藏（可选） | `extras/voice_hide/lyra_tips_eq100l_hook.js` + `dsh_voice_hide_watch.sh` + `dsh_voice_hide.rc` | Frida hook `voice_engine`：隐藏语音状态栏/波形/顶部对话，覆盖「正在听…」等更广的语音 UI | 可选；先修好首页气泡的权限层；仍看到前台语音窗再装 |

语音气泡有两层：应用内的 `OverlayService.suppressVoiceTips()` 把 `sys.sgmw.statusbar_state` 置 0、压制首页待机的「试试说…」气泡（需要 `WRITE_SECURE_SETTINGS`）；`extras/voice_hide/` 是更广的 Frida 语音窗口 hook。**本车两层都在运行**；详见 [VOICE-BUBBLE.md](VOICE-BUBBLE.md) 与 [extras/voice_hide/README.md](../extras/voice_hide/README.md)。

## 安装（root）

假设你已把文件放到 `/data/local/tmp/`、且 `adb shell su -c ...` 可用（按你车机的 root 方式替换）。所有脚本都需要 `chmod 755`，`/system/etc/init/*.rc` 需要 `644`、`restorecon`。

| 仓库文件 | 目标路径 |
|---|---|
| `extras/energy_watch.sh` | `/system/etc/dsh_energy_watch.sh` |
| `extras/dsh_energy_watch.rc` | `/system/etc/init/dsh_energy_watch.rc` |
| `extras/battery_tap.sh` | `/system/etc/dsh_battery_tap.sh` |
| `extras/dsh_battery_tap.rc` | `/system/etc/init/dsh_battery_tap.rc` |
| `extras/theme_watch.sh` | `/system/etc/dsh_theme_watch.sh` |
| `extras/dsh_theme_watch.rc` | `/system/etc/init/dsh_theme_watch.rc` |
| `extras/boot_autostart.sh` | `/system/etc/dsh_boot_autostart.sh` |
| `extras/dsh_boot_autostart.rc` | `/system/etc/init/dsh_boot_autostart.rc` |
| `extras/systemui/dsh_sysui_hide_watch.sh` | `/system/etc/dsh_sysui_hide_watch.sh` |
| `extras/systemui/dsh_sysui_hide.rc` | `/system/etc/init/dsh_sysui_hide.rc` |
| `extras/systemui/hide_messagebox.js` | 源文件；需编译/桥接后放 `/data/local/dsh/hide_messagebox_bridged.js`（见 `extras/systemui/README.md`） |
| `extras/voice_hide/dsh_voice_hide_watch.sh` | `/system/etc/dsh_voice_hide_watch.sh` |
| `extras/voice_hide/dsh_voice_hide.rc` | `/system/etc/init/dsh_voice_hide.rc` |
| `extras/voice_hide/lyra_tips_eq100l_hook.js` | `/data/local/dsh/lyra_tips_eq100l_hook.js`（另需 Frida 二进制 `/data/local/dsh/frida-lingfans`，仓库不带） |

在 root shell 中（把 `/data/local/tmp/<file>` 替换为实际来源）：

```sh
cp /data/local/tmp/dsh_energy_watch.sh /system/etc/dsh_energy_watch.sh
cp /data/local/tmp/dsh_battery_tap.sh /system/etc/dsh_battery_tap.sh
cp /data/local/tmp/dsh_theme_watch.sh /system/etc/dsh_theme_watch.sh
cp /data/local/tmp/dsh_boot_autostart.sh /system/etc/dsh_boot_autostart.sh
cp /data/local/tmp/dsh_sysui_hide_watch.sh /system/etc/dsh_sysui_hide_watch.sh
cp /data/local/tmp/dsh_energy_watch.rc /system/etc/init/dsh_energy_watch.rc
cp /data/local/tmp/dsh_battery_tap.rc /system/etc/init/dsh_battery_tap.rc
cp /data/local/tmp/dsh_theme_watch.rc /system/etc/init/dsh_theme_watch.rc
cp /data/local/tmp/dsh_boot_autostart.rc /system/etc/init/dsh_boot_autostart.rc
cp /data/local/tmp/dsh_sysui_hide.rc /system/etc/init/dsh_sysui_hide.rc
chmod 755 /system/etc/dsh_*.sh
chmod 644 /system/etc/init/dsh_*.rc
restorecon -R /system/etc/init /system/etc/dsh_energy_watch.sh /system/etc/dsh_battery_tap.sh /system/etc/dsh_theme_watch.sh /system/etc/dsh_boot_autostart.sh /system/etc/dsh_sysui_hide_watch.sh
```

语音 hook 还需要：自行准备的 Frida 二进制 `/data/local/dsh/frida-lingfans`，以及从 `/data/local/tmp/lyra_tips_eq100l_hook.js` 复制到 `/data/local/dsh/lyra_tips_eq100l_hook.js` 的 hook；watcher/rc 的安装与完整验证见 [extras/voice_hide/README.md](../extras/voice_hide/README.md)。

然后重启车机（或 `setprop ctl.start dsh_battery_tap` 等，具体看你系统的 init 支持）。日志：

- `/data/local/dsh/energy_watch.log`
- `/data/local/dsh/battery_tap.log`
- `/data/local/dsh/theme_watch.log`
- `/data/local/dsh/boot_autostart.log`
- `/data/local/dsh/sysui_hide_watch.log`
- `/data/local/dsh/voice_hide_watch.log`

## 各组件细节

### energy_watch.sh（v0.6.28 主基线来源）

- 每 2 秒查 `/data/user/0/com.sgmw.lingos.setting/databases/energycenter`：
  `SELECT avg(y) FROM Point WHERE x >= (SELECT max(x) FROM Point)-20;`
  这是设置页「能量中心 → 平均电耗」的计算（近 20km 平均）
- 将结果写到 `Settings.Global dsh_energy_avg_kwh100`，例如 `12.0890179881721`；App 用两位小数显示 `12.09`
- 需要 root（DB 属 `system:system` 0660；App UID 10041 不能直接读）；不依赖 Frida
- 本车 2027-01-02 验证：helper 开机自启 `running`；键值 `12.0890179881721`；APP 日志 `baseline 12.0890[settings]`
- 注意：toybox `awk` 的 `BEGIN{...exit}` 在这个 Android 9 上会 segfault，脚本里改成了 `awk print` 校验，别改回 `exit`
- 官方平均电耗的来源、公式、回退见 [ALGORITHM.md](ALGORITHM.md)；设置 DB 数据链路见 [DATA-SOURCES.md](DATA-SOURCES.md)
- 如果删掉这个脚本/不再运行：设置键会保留上一次值（Settings.Global 持久），App 会继续用旧值而不是立即回退；只有键被清掉或无效时才回退 50km

### battery_tap.sh（必须，要卡片）

- 顶栏悬浮窗是 `FLAG_NOT_TOUCHABLE`；且原车 SystemUI 的 StatusBar 窗口层级比 overlay 高，顶条收不到正常触摸
- 所以用 root 服务直接读 `/dev/input/event2`（本车 e230-input）的 `input_event` 24 字节记录；`od -N24` 持久 fd（`getevent | while read` 在部分设备上会被块缓冲，不能实时）
- 支持 `ABS_X/ABS_Y`（本车用这个）与 `ABS_MT_POSITION_X/Y`；`BTN_TOUCH` 330 判断按下/抬起
- 热区（C2e）：`x 198..260, y 22..68`
- UP 时若命中，调用：
  `am startservice -n com.dsh.yunduo.overlay/.OverlayService -a com.dsh.yunduo.action.TOGGLE_ENERGY`
- 改布局/字体/分辨率后要重测热区；改动 `battery_tap.sh` 里的 x/y 判断或 `InfoBarView` 位置

### theme_watch.sh

- 每 2 秒查 `/data/user_de/0/com.sgmw.themestore/databases/sf_db`：
  `select statusBarDarkMode from mine_wallpaper where isApplyed=1 order by applyTime desc limit 1;`
- `1`=暗壁纸 → 顶栏白字；`0`=亮壁纸 → 黑字
- 写到 `Settings.Global dsh_theme_statusbar_dark`；应用每秒读一次。
- 如果主题数据库路径/表名随 OTA 改变，脚本会失效；可以优先让 Frida 的 `dsh_topbar_text_white` 工作（优先级更高）

### extras/systemui/hide_messagebox.js

- 在 SystemUI 进程里查找 `com.android.systemui.plugin.statusbar.StatusBarView`，把 `mVB.messagebox` 设 `GONE`，并清除点击
- 每 3 秒重新检查，防止 SystemUI 重建视图后恢复
- 同时把 `mVB.time` 的实际字色（白/黑）写入 `Settings.Global dsh_topbar_text_white`
- **不隐藏搜索、不移动头像**（C2e 版本；以前的搜索隐藏/头像偏移实验已撤回）
- 需要 Frida 17 + Java bridge；搭建见 `extras/systemui/README.md`
- 没有这个脚本时：顶栏仍显示，但原消息中心图标可能留在原位并与内容重叠；字色回退到 `dsh_theme_statusbar_dark` 或默认黑字

### extras/voice_hide/（可选，语音窗口层）

- 来自作者车机 `/data/local/dsh/lyra_tips_eq100l_hook.js` 的 LINGFANS Lyra tips hook（**非本仓库原创**，脚本内含 frida-java-bridge；499,591 B）
- hook `com.desay_svautomotive.voice_engine` 的 `StatusBarWindowManager`（showStatusBarWindow/showVoiceWave/windowAddView 等）和 `WindowManagerImpl.addView`，隐藏语音状态栏/波形/顶部对话等
- 需要 root + Frida 二进制 `/data/local/dsh/frida-lingfans`（仓库不带）
- 本车 2026-12-30 检查：`init.svc.dsh_voice_hide=running`、`debug.lf.lyra_tips_hook_state=installed`、pid 1871 与 voice_engine 一致、日志 `status_fields_hidden count=1`
- 它不替代 `suppressVoiceTips()`；首页待机气泡先解决权限层，前台语音窗再靠本件
- 详见 [extras/voice_hide/README.md](../extras/voice_hide/README.md)

### boot_autostart.sh（可选）

- 等 `sys.boot_completed=1` 后等 30 秒 → 点击左侧栏分屏按钮（45,850）→ 左辅助行车（500,480）→ 右导航（823,240）
- 休眠唤醒：以 loop uptime gap≥30s 检测真实休眠；唤醒后再等 30 秒 → HOME → 分屏 → 辅助 → 导航；按当前焦点判断是否已分屏，避免误点
- 依赖原厂桌面布局和 1920×1080 坐标；其它分辨率/桌面版本需重新量坐标
- 它不属于续航功能；可以不装

## 卸载

移除对应 `/system/etc/init/*.rc` 和 `/system/etc/dsh_*.sh`，重启即可；不影响 APK。  
如果装了 `hide_messagebox` 的 watcher，移除后重启（或重启 SystemUI）原消息图标会自动恢复，因为它是运行时修改，没有动系统 APK。  
如果装了 `voice_hide`，移除它的 rc/watcher 后重启即可恢复语音窗口（hook 的隐藏是运行时生效，没有改原厂 APK）。  
如果移除 `energy_watch`，`dsh_energy_avg_kwh100` 会保留最后值、APP 继续使用旧值；如需立即回退 50km，执行 `adb shell settings delete global dsh_energy_avg_kwh100` 后重启 APP。
