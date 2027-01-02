# Changelog（摘要）

版本号以 `AndroidManifest.xml` 的 `versionName/versionCode` 为准；本仓库当前版本为 **v0.6.28 / code34**（v0.6.27/code33 仍保留在 prebuilt）。

| versionName | code | 摘要 |
|---|---:|---|
| **0.6.28-settings-avg** | 34 | **百公里电耗改取车机设置平均电耗**：`energy_watch.sh` 从设置 App `energycenter` DB 取近20km `avg(y)` → `Settings.Global dsh_energy_avg_kwh100` → 插件每秒读；能量卡片显示两位小数；50km 仅作 fallback |
| 0.6.27-c2e-position-fixed | 33 | **C2e 最终版**：顶栏窗口 x=205/w=435；搜索/头像原位；主组不缩；PWR/小电池 73% 且底边对齐 SOC 条底边；能量卡片同宽 435；固定 PWR 源点防漂移 |
| 0.6.26-c2e-search-kept | 32 | C2e 首版（随后 PWR 源点固定、右移 1px 修正） |
| 0.6.25-restore-original | 31 | 撤销方案 B：搜索恢复可见可点、头像回到 124–169、overlay 回 x=273、LOW=388、热区 266–328 |
| 0.6.24-avatar-first | 30 | 方案 B（隐藏搜索/头像左移）— **已撤销，不要使用** |
| 0.6.23-tight-gap | 29 | 主组两侧 20px 收拢版（v0.6.23 原始布局） |
| 0.6.22-centered-gap | 28 | 以分屏中心线对称留白 |
| 0.6.20-balanced-main-group | 26 | 主组居中/间距调整 |
| 0.6.19-nav-side-battery | 25 | 小电池组移到导航侧 |
| 0.6.18-topbar-actual-color | 24 | 隐藏消息中心图标；顶栏字色改读 SystemUI 实际字色；overlay 左移 |
| 0.6.16-panel-theme | 22 | 能量卡片用夜间/白天调色；顶栏颜色与卡片分开处理 |
| 0.6.15-wallpaper-color | 21 | 顶栏字色只看壁纸 `statusBarDarkMode`，不再用夜间模式 |
| 0.6.14-theme-adaptive | 20 | 主题/壁纸自适应配色；`theme_watch.sh` |
| 0.6.13-battery-icon-tap | 19 | 点动力电池图标开关能量卡片（root evdev） |
| 0.6.12-energy-panel | 18 | 可展开能量卡片 |
| 0.6.11-range-fix | 17 | 跨日重置与电量累计修复 |
| 0.6.10 及以前 | 16 | 顶栏原型、字体/电量条/间距调整、PWR 下标 |

## 2026-12-30：补充「语音助手气泡」说明

- 新增 [VOICE-BUBBLE.md](VOICE-BUBBLE.md)：说明 `OverlayService.suppressVoiceTips()` 的适用范围（首页待机气泡）、`WRITE_SECURE_SETTINGS` 权限前提、车友排查命令，以及“正在听…”语音前台窗不在覆盖范围（旧的 Frida 语音 hook 未纳入本仓库）。
- README / INSTALL FAQ / COMPANION-SCRIPTS 增加对应入口与说明；**应用代码与 APK 未改动**。

## 2026-12-30 追加：补入旧 LINGFANS 语音窗口 hook（可选）

- 从作者车机 `/data/local/dsh` 取回 LINGFANS Lyra tips hook 原文件（`lyra_tips_eq100l_hook.js`，499,591 B，已带 frida-java-bridge）及 `dsh_voice_hide_watch.sh` / `dsh_voice_hide.rc`，作为可选件放入 `extras/voice_hide/`（**非本仓库原创**，来源详见 [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md)）。
- 本车 2026-12-30 检查：`WRITE_SECURE_SETTINGS granted=true`、`secureWriteGranted=true`、`sys.sgmw.statusbar_state 1 -> 0`、`init.svc.dsh_voice_hide=running`、`debug.lf.lyra_tips_hook_state=installed`、pid 1871 与 voice_engine 一致；两层同时在跑。
- `VOICE-BUBBLE.md`、README、INSTALL、COMPANION-SCRIPTS 同步更新；Frida 二进制仍不随仓库提供。

## 2027-01-02：百公里电耗改取车机设置平均电耗（v0.6.28）

- **原因**：旧 50km 自算基线不准（本车当时 `baseline 7.12` → 续航约 571km；设置页平均电耗 12.09）。
- **新主基线**：设置 → 能量中心「平均电耗」= 设置 App `energycenter` DB 的 `Point` 表近 20km `avg(y)`（本车 12.0890179881721 → 显示 12.09）。
- 新增 root helper `extras/energy_watch.sh` + `extras/dsh_energy_watch.rc`：每 2 秒执行 `SELECT avg(y) FROM Point WHERE x >= (SELECT max(x) FROM Point)-20;`，写 `Settings.Global dsh_energy_avg_kwh100`。
- APP 改动：`RangeEngine.update(s, settingsAvg)` 优先用设置平均电耗；`OverlayService` 每秒读 `dsh_energy_avg_kwh100`；能量卡片 `%.2f`；日志标 `[settings]` / `[50km-fallback]`。
- 验证：车机重启后 `dsh_energy_watch=running`、键 = `12.0890179881721`、APP v0.6.28 日志 `baseline 12.0890[settings]`、续航 `337km`（同 40.7kWh）。
- 版本：**v0.6.28 / code34**（APK：`app/prebuilt/YunduoOverlay-v0.6.28-settings-avg.apk`，与旧版同签名）；旧 v0.6.27 APK 仍保留。
- 文档：ALGORITHM、DATA-SOURCES、README、INSTALL、COMPANION-SCRIPTS、HISTORY 同步更新。

更详细的取舍与踩坑见 [HISTORY.md](HISTORY.md) 与 [LAYOUT.md](LAYOUT.md)。

## 2026-12-30 追加：构建工具文档

- 新增 [BUILD-TOOLS.md](BUILD-TOOLS.md)：构建工具/版本、安装命令、本机实测组合、可选 Frida 工具、以及为什么第三方工具二进制不提交到仓库
- 新增根目录 `android-sdk-packages.txt`（`platforms;android-36`、`build-tools;35.0.0`、`platform-tools`）
- README 增加「构建工具」小节；INSTALL 构建章节加链接；未改应用代码/APK
