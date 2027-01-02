# 宝骏云朵 EQ100 · 动态续航顶栏（Yunduo Overlay）

![C2e 动态续航顶栏](screenshots/topbar-c2e.png)

在原厂桌面左上角绘制一条「动态续航」状态条：**动态续航 km / 剩余电量 kWh / 实时功率 kW / 12V 电压 V**，并保留原车搜索、头像不动。

> 个人技术研究与车机 DIY 项目，**非官方方案**，与主机厂/供应商无关。
> 只涉及**车机 Android 侧**的悬浮窗、车况只读与少量 root 配套脚本，**不修改仪表固件、不写入车辆控制**。
> 安装需要 root 与可写 `/system`；风险自负，详见 [安全与回退](#安全与回退)。

## 当前效果

- 位置：原厂桌面顶栏左侧；搜索（36–69）、头像（124–169）保持原厂位置不动
- 分组（C2e 布局：v0.6.27 实车确定、v0.6.28 沿用；1920×1080 / density 160 / 左分屏边界 x=640）
  - 动力电池组：**206–419**，**不缩放**
  - `PWR 0.3kW`：**433–513**（约 73%）
  - 12V 小电池 + 电压：**526–603**（约 73%）
  - 左留白 36 / 头像→内容 36 / 右留白 36；PWR、小电池与 SOC 条**底边对齐 y≈63**
- 点击顶栏的动力电池图标，会在下方弹出 **能量卡片**（宽 435，x=205–640）：

![能量卡片](screenshots/energy-card-c2e.png)

能量卡显示：百公里电耗（读取车机设置「能量中心 → 平均电耗」，近20km 平均、显示两位小数；读不到时回退旧 50km 加权）、瞬时功率、剩余续航、电池电量、SOC 百分比与电量条。
点动力电池图标再次点击可收起；点卡片任意位置也可收起。

> 截图为 v0.6.28 实车（2027-01-02）：车机设置平均电耗 12.09 kWh/100km → 动态续航 337 km（40.7kWh）。

## 主要特性

- **直接用原车 `CarPropertyManager` 数据**：不依赖第三方桌面/Provider，不依赖手机或网络
- **动态续航**：`当前可用电量 ÷ 车机设置平均电耗 × 100`（设置 → 能量中心「平均电耗」，近 20km 平均），不是简单按 SOC 线性折算
- **平均电耗取车机设置**：由 root helper [extras/energy_watch.sh](extras/energy_watch.sh) 读取设置 App 的 `energycenter` DB 并发布到 `Settings.Global dsh_energy_avg_kwh100`；插件每秒读取
- **回退**：读不到设置值时，仍用内部 50km 加权电耗（按里程/电量变化滚动统计，超过 50km 按比例遗忘）
- **顶栏字色**：优先用 SystemUI 实际时钟字色（由可选 Frida 脚本发布），否则回退到壁纸 `statusBarDarkMode`；白天/黑夜与亮/暗壁纸都可读
- **能量卡片**：深/浅色跟随系统夜间模式
- **开机自启**：`BootReceiver` 接收 `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED`
- **配套脚本**：电池图标触摸热区、主题监听、自动分屏、隐藏原消息中心图标、语音窗口 Frida hook（`extras/voice_hide/`）、**车机设置平均电耗读取（`extras/energy_watch.sh`，要取设置值就必需）**

## 语音助手气泡

- **已实现**：原厂桌面首页待机的「试试说…」小奇语音气泡，由 `OverlayService.suppressVoiceTips()` 每秒把 `Settings.Global sys.sgmw.statusbar_state` 置 0。**前提是应用已拿到 `WRITE_SECURE_SETTINGS`**（系统特权安装 + 白名单；详细前提见下方）。
- **可选第二层**：按语音键/唤醒词后的「正在听…」等语音前台窗口不在 `statusbar_state` 覆盖范围；旧车机用 LINGFANS Lyra tips Frida hook 隐藏语音状态栏/波形/顶部对话，已整理为 [extras/voice_hide/](extras/voice_hide/README.md)（需 root + Frida 二进制，脚本非本仓库原创）。
- 车友反馈“气泡还在”时，先看 [docs/VOICE-BUBBLE.md](docs/VOICE-BUBBLE.md)：查 `secureWriteGranted` 是否 true、`sys.sgmw.statusbar_state` 是否为 0、是否真的 system-priv 安装、改权限后是否重启了服务；设置值已经是 0 但仍看到「正在听…」时，再装 `extras/voice_hide/`。
- 注意：`extras/systemui/hide_messagebox.js` 隐藏的是**原厂消息中心图标**，不是语音气泡。

## 数据来源

`CarReader` 通过 `android.car.Car` 反射连接 `CarPropertyManager`（实际为 vendor 属性，数值为十六进制 ID）：

| 属性 | ID | 用途 |
|---|---|---|
| `VEC_CURRENT_VOLTAGE` | `0x21605057` | 动力电池电压 V |
| `VEC_INSTANT_CURRENT` | `0x21605058` | 瞬时电流 A |
| `BATTERAY_VOLTAGE`（原字段拼写如此） | `0x21405156` | 12V 低压电池电压，原值 mV → V |
| `AVAILABLE_BATTERY_ENERGY` | `0x21605132` | 可用电量 kWh |
| `ENERGY_SOC_VALUE` | `0x21405018` | BMS SOC % |
| `PERF_ODOMETER` | `0x21605138` | 总里程 km |
| `REMAIN_ODO` | `0x21605044` | 原车剩余续航 raw（仅读取，不参与动态续航计算） |
| `CAR_SPEED` / `CURRENT_GEAR` | `0x21405019` / `0x21405021` | 车速 / 档位 |

**百公里电耗（主基线）**：来自车机设置 App 的「能量中心 → 平均电耗」（`energycenter` Room DB 近 20km 平均）。插件本身不能读另一个 App 的私有 DB，所以由 root helper `extras/energy_watch.sh` 读取并发布到 `Settings.Global dsh_energy_avg_kwh100`，插件每秒读该键。未安装 helper / 读取失败时回退内部 50km 加权基线。

更多（权限、单位、反射原因、`REMAIN_ODO` 为何不用、设置 DB 链路）见 [docs/DATA-SOURCES.md](docs/DATA-SOURCES.md)。

**动态续航算法**、状态键、初始化种子（重要）与重置方法见 [docs/ALGORITHM.md](docs/ALGORITHM.md)。

## 仓库结构

```text
eq100-dynamic-range/
├── android-sdk-packages.txt         # sdkmanager 组件清单（android-36 / build-tools 35.0.0 / platform-tools）
├── app/
│   ├── AndroidManifest.xml
│   ├── build.ps1                    # 可传参的通用构建脚本（需要 JDK + Android build-tools）
│   ├── src/com/dsh/yunduo/overlay/  # 8 个 Java 源文件
│   ├── assets/                      # Montserrat 字体 + OFL 许可
│   ├── system/privapp-permissions-dsh-yunduo.xml
│   └── prebuilt/                    # v0.6.28 当前 APK + v0.6.27 旧版
├── extras/
│   ├── energy_watch.sh / dsh_energy_watch.rc   # 读取设置平均电耗 → Settings.Global（root）
│   ├── battery_tap.sh / dsh_battery_tap.rc     # 点电池图标开关卡片（root evdev）
│   ├── theme_watch.sh / dsh_theme_watch.rc     # 壁纸明暗 → Settings.Global
│   ├── boot_autostart.sh / dsh_boot_autostart.rc # 可选：开机/唤醒自动分屏
│   ├── systemui/                               # 隐藏原消息中心图标 + 发布顶栏字色
│   └── voice_hide/                             # 可选：LINGFANS Frida 语音窗 hook（需自备 Frida 二进制）
├── screenshots/
├── docs/
│   ├── ALGORITHM.md
│   ├── DATA-SOURCES.md
│   ├── LAYOUT.md
│   ├── COMPANION-SCRIPTS.md
│   ├── INSTALL.md
│   ├── HISTORY.md
│   ├── CHANGELOG.md
│   ├── BUILD-TOOLS.md         # 构建工具、版本、安装、版权说明
│   └── VOICE-BUBBLE.md        # 语音助手气泡：屏蔽范围、权限前提、排查命令
├── THIRD_PARTY_NOTICES.md
└── README.md
```

## 兼容性与前置条件

- 实测车型：**宝骏云朵 EQ100**（车机 Android 9，API 28，`spm8666p2_64_car`）
- 实测屏幕：**1920×1080、density 160**；左侧分屏边界 **x=640**；原厂桌面为 `com.sgmw.lingos.eq100.launcher`
- 需要 **root + 可写 `/system`**；本应用必须以**系统特权应用**（`/system/priv-app`）安装，否则读不到 `CAR_VENDOR_EXTENSION` / `CAR_MILEAGE` 等 vendor 属性
- 需要原车 CarService 中对应 vendor 属性存在；其他车型/其他系统版本不可直接套用
- 可选脚本依赖原厂布局坐标、触摸设备节点（`/dev/input/event2`）、主题数据库、SystemUI 插件等，**升级车机系统后需重新验证**
- **不涉及**仪表固件、eMMC、SR 投屏；那些在另一个仓库：[eq100-sr-instrument](https://github.com/dangweisheng/eq100-sr-instrument)

## 安装（简称）

**这不是刷仪表固件。** 这是把 APK 作为系统特权应用安装到车机，并加可选 root 脚本。

1. 阅读 [docs/INSTALL.md](docs/INSTALL.md)。先备份/确认能恢复；全部操作在驻车时进行。
2. 安装 `app/prebuilt/YunduoOverlay-v0.6.28-settings-avg.apk` 到 `/system/priv-app/YunduoOverlay/`，同时放 `app/system/privapp-permissions-dsh-yunduo.xml` 到 `/system/etc/permissions/`；`restorecon` 后重启。
3. 授权：
   ```sh
   adb shell appops set com.dsh.yunduo.overlay SYSTEM_ALERT_WINDOW allow
   adb shell pm grant com.dsh.yunduo.overlay android.permission.WRITE_SECURE_SETTINGS
   ```
4. 启动应用一次，或：
   ```sh
   adb shell am startservice -n com.dsh.yunduo.overlay/.OverlayService
   ```
5. 配套脚本的安装（点电池图标展开卡片、主题色、隐藏原消息图标等）见 [docs/COMPANION-SCRIPTS.md](docs/COMPANION-SCRIPTS.md)。
   - **要取车机设置里的百公里电耗（v0.6.28 主基线）**：必须安装 `extras/energy_watch.sh` + `extras/dsh_energy_watch.rc`（root init 服务）；未装/读不到时回退 50km 自算。详见 [docs/COMPANION-SCRIPTS.md](docs/COMPANION-SCRIPTS.md)。
   - 若要得到和截图一致的 C2e 排版，**需要**安装 `extras/systemui/` 的隐藏消息图标脚本（它同时提供真实顶栏字色）；Frida 二进制与 Java bridge 不在本仓库内，见该文档。
6. 卸载/恢复见 [docs/INSTALL.md](docs/INSTALL.md#卸载--还原)。

## 构建工具

构建 APK **不需要 Android Studio / Gradle / NDK**；`app/build.ps1` 直接调用命令行工具：

| 类别 | 需要 |
|---|---|
| Java | **JDK 17+**（`javac` / `keytool`） |
| Android SDK | **build-tools**（`aapt2` / `d8` / `zipalign` / `apksigner`）+ `android.jar`（API 28+；实测 android-36） |
| 构建脚本 | **PowerShell**（`app/build.ps1`）+ **Python 3**（zip 小步骤） |

完整清单、安装命令、实测版本与“为什么不在仓库里放工具二进制”见 **[docs/BUILD-TOOLS.md](docs/BUILD-TOOLS.md)**；SDK 组件可用仓库根的 **[android-sdk-packages.txt](android-sdk-packages.txt)** 配合 `sdkmanager --package_file=...` 安装。

> 可选 Frida 相关工具（Node.js、`frida-compile`、Frida 二进制）只影响 `extras/systemui`/`extras/voice_hide`，不影响 APK 构建；见 BUILD-TOOLS。

## 安全与回退

- 本应用对车辆只做**只读** `CarPropertyManager.getProperty()`；`CarReader` 不调用任何 setProperty/车控接口。
- 悬浮窗是 `TYPE_APPLICATION_OVERLAY`、不抢焦点；顶部条本身不可触摸，所以点电池图标用的是 root 触摸监听脚本（读 evdev 后只发一条 `TOGGLE_ENERGY` 服务 intent）。
- 需要 root 的是配套脚本和安装步骤；不是应用本身去获取 root。
- `Settings.Global`：应用会把 **`sys.sgmw.statusbar_state` 置 0**，用于隐藏原厂语音提示气泡（`OverlayService.suppressVoiceTips()`，需要 `WRITE_SECURE_SETTINGS`）；同时读取 `dsh_energy_avg_kwh100`（`energy_watch.sh` 从设置 App 平均电耗发布）、`dsh_topbar_text_white`（Frida）和 `dsh_theme_statusbar_dark`（`theme_watch.sh`）。**应用不写 `dsh_*` 键**；写这些键的是对应的 root 配套脚本。
- 所有改动都在车机 `/system` 与用户态 files；**不刷写任何固件**。但改系统分区/系统 UI 附挂脚本仍有风险：可能无法开机到原厂桌面、SystemUI 异常等。请自行保留恢复方案。
- 动态续航是估算值，不应当作安全/续航保障依据；不同驾驶习惯、温度、空调负载都会影响实际续航。

## 已知限制

- 无设置界面：总电量 `43.4kWh`、回退用的初始基准 `12.8kWh/100km` / 50km 窗口仍是源码常量/初值
- **百公里电耗取车机设置需要 root helper**：`energy_watch.sh` 依赖 `com.sgmw.lingos.setting` 的 `energycenter` DB 路径和 `Point` 表；**未装 helper、DB 无数据或设置结构变化时会回退 50km 自算**，数字可能明显不同（日志会标 `[50km-fallback]`）
- 设置页的「平均电耗」是**近 20km 平均电耗**（不是全行程）；短时/温度/空调等仍会造成实际续航偏差
- **首次运行种子**：`RangeEngine` 的首次启动种子包含作者旧桌面的迁移值（今日 70.6km / 11.1kWh），只影响今日统计与回退窗口；全新安装建议按 [docs/ALGORITHM.md](docs/ALGORITHM.md#初始种子--重置) 清零 `SharedPreferences` 或改 `RangeEngine` 常量
- 50km 仅在回退时使用，按比例遗忘近似，不是严格逐段 FIFO
- 只显示 4 项顶栏值；今日行程/今日耗电只存在状态中，没有 UI 入口
- C2e 布局、能量卡片、触摸热区、boot/主题脚本的坐标均绑定 1920×1080 / 分屏 640 布局；改主题/分辨率/桌面版本需重测
- 应用以 `debuggable=true` 方式构建（便于调试）；不是安全加固版本
- 未在其它车型、其它系统版本、其它分辨率上验证
- 由于使用原厂 vendor 属性与 root 脚本，**系统 OTA 后可能失效/需重新适配**

## 版本

- 当前版本：**v0.6.28 / versionCode 34**（`0.6.28-settings-avg`）——百公里电耗改读车机设置「平均电耗」；布局沿用 C2e
- C2e 最终布局说明：[docs/LAYOUT.md](docs/LAYOUT.md)；变更摘要：[docs/CHANGELOG.md](docs/CHANGELOG.md)
- 预编译 APK：`app/prebuilt/YunduoOverlay-v0.6.28-settings-avg.apk`（旧版 `YunduoOverlay-v0.6.27-c2e.apk` 仍保留；请核对 `app/prebuilt/SHA256SUMS.txt`）

## 许可与致谢

- 本仓库**未附开源许可证**（与作者的 `eq100-sr-instrument` 仓库一致）；代码与文档为个人项目，仅供个人学习、研究使用，未经许可请勿商用或二次分发。
- Montserrat Regular 字体来自 Montserrat 项目，SIL Open Font License 1.1；许可见 `app/assets/Montserrat-OFL.txt`。
- 可选 SystemUI 隐藏脚本依赖 [Frida](https://frida.re/) / frida-java-bridge（第三方，未随仓库分发二进制）。
- 参考过的公开资料：五菱/宝骏车机社区与 `eq100-sr-instrument` 相关研究；具体来源见 `docs/HISTORY.md`。

## 相关项目

- [eq100-sr-instrument](https://github.com/dangweisheng/eq100-sr-instrument)：宝骏云朵 EQ100 仪表 SR 投屏改造（另一条独立技术路线，内含仪表固件；与本仓库互不依赖）
