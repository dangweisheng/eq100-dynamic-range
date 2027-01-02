# 开发史 / 设计取舍

这个仓库是从 2026-12-22～12-25 的迭代中整理出来的最终可复现版本。下面只记录影响设计的关键节点和踩过的坑。

## 起点：用原车属性算出动态续航

- 目标不是重复原仪表按 SOC 的线性续航，而是用**可用电量 + 实际电耗**估算（v0.6.28 起实际电耗优先取车机设置的平均电耗；旧 50km 自算仅回退）
- 一开始依赖第三方桌面的 Provider；后来发现原车就能直接通过 `CarPropertyManager` 读 vendor 属性，于是改为**独立应用**，不再需要第三方桌面
- 顶栏位置选在原厂桌面左侧，原消息图标之后；样式按原厂/第三方风格自绘（Montserrat 字体、电量条、电池叠层图标）

## 关键迭代

| 版本 | 变化 |
|---|---|
| v0.6.0–0.6.10 | 顶栏原型；位置/字体/电量条宽度多次微调；PWR 的 `WR` 下标缩小 |
| v0.6.11 `range-fix` | 修复跨日重置 bug、单边电量累计 bug（电量下降才累计） |
| v0.6.12 `energy-panel` | 新增能量卡片（百公里电耗/瞬时功率/剩余续航/电量/SOC） |
| v0.6.13 `battery-icon-tap` | 顶条不可触摸，增加 root evdev 触摸脚本：点动力电池图标开关卡片 |
| v0.6.14–0.6.16 | 主题自适应；最终确定：**顶栏字色看壁纸 `statusBarDarkMode`**，**卡片用夜间/白天**；`theme_watch.sh` 发布壁纸状态 |
| v0.6.18 | 隐藏原消息图标（Frida）+ 从 SystemUI 时钟实际字色发布顶栏字色；overlay 左移 |
| v0.6.19–0.6.23 | 把 12V 小电池组放到导航侧/共享分屏边界等多次排版实验，最后 v0.6.23 为 20px 两侧间距 |
| v0.6.24 方案B | 曾隐藏搜索、头像左移 88px，把 PWR/小电池都放进左屏；**被用户否决**（搜索必须保留、头像不能动） |
| v0.6.25 | 回退：搜索和头像恢复原厂位置；Frida 只保留隐藏消息图标 + 发布字色 |
| **v0.6.27 C2e** | **最终**：搜索 36–69、头像 124–169 原位；主组不缩（206–419）；PWR/小电池 73%（433–513 / 526–603）；两组底边对齐 SOC 条底边 y63；左/头像/右 36px |
| **v0.6.28 settings-avg** | 百公里电耗改取车机设置「能量中心 → 平均电耗」（近20km）；`energy_watch.sh` 读设置 App 的 `energycenter` DB，写 `Settings.Global dsh_energy_avg_kwh100`；旧 50km 仅作 fallback；卡片显示两位小数 |

## C2e 的由来

用户的约束是：

- 搜索必须保留
- 头像位置不能动
- 全部内容在左侧分屏（x<640）
- 动力电池组不能缩放；空间不够时**只允许**缩 PWR 0.3kW 和 12V 小电池信息

评估过：

- 严格按“头像左缘 124 = 右留白 124”：内容区 178–515，PWR/小电池要缩到约 52%，字太小 → **C1，未采用**
- 以整行最左的搜索图标算左留白 36 = 右留白 36，头像→内容 36；PWR/小电池 73% → **C2e，采用**

最终测量与说明见 [LAYOUT.md](LAYOUT.md)。

## 踩过的坑

- **顶条收不到触摸**：StatusBar 窗口层级（171000）高于普通 overlay（121000）；试过 `TYPE_SYSTEM_ALERT` 被系统拒绝（BadTokenException），最终改用 root evdev 触摸监听
- **`getevent | while read` 不实时**：stdio 块缓冲；最终直接 `od -N24` 读 input_event 记录
- **Car API 不自动连接**：`Car.createCar` 后要手动 `connect()`，`ServiceConnection` 不能 null
- **车机字体**：顶栏字体用 Montserrat Regular（来自原厂 Launcher 的 `res/0u.otf`）；本仓库按 OFL 附带字体
- **Frida 17 没有全局 Java**：`hide_messagebox.js` 需要 frida-java-bridge bundle；不是直接能 `frida -l` 跑的
- **主题字色不能只看 night mode**：实际顶栏字色主要跟壁纸 `statusBarDarkMode` 走，夜间+白壁纸也会黑字
- **电量变化要在行驶时才算**：驻车/充电的电量变化不能当作行驶电耗；dOdo 限制 0.001–5km 过滤抖动/跳变
- **动态续航不是原车 `REMAIN_ODO`**；原车值只读但没用于计算
- **自算 50km 电耗可以偏得很多**：v0.6.27 在本车一度算出 baseline 7.12 → 续航 571km；改用设置页近20km 平均 12.09 → 337km。自算窗口易受充放电跳变/样本少/里程累计影响；现在只作 fallback
- **设置 App 的平均电耗在私有 Room DB 里**：`/data/user/0/com.sgmw.lingos.setting/databases/energycenter`（`Point` 表，近20km `avg(y)`），插件 UID 10041 不能直读；必须 root helper 写 `Settings.Global` 或读 DB
- **toybox awk 的 `exit` 会 segfault**：`energy_watch.sh` 校验数值时不能用 `BEGIN{...exit}`；改成 awk `print` 后比较结果

## 没有纳入本仓库的东西

- 旧的 53KB 开发日志、逐次 IP/设备部署记录（含个人网络信息）→ 已剔除
- 原厂 APK（`SGMWLauncherNew.apk`、`SGMWAuto.apk` 等）→ 不在本仓库
- 签名 keystore、个人签名口令 → 不提交
- 温度/HVAC 探针等实验性脚本 → 不纳入；`suppressVoiceTips()` 保留在应用代码中，用于隐藏首页语音气泡；旧 LINGFANS 语音窗口 hook 后来作为可选件补入 `extras/voice_hide/`（2026-12-30）
- **仪表 eMMC / SR 投屏相关** → 独立仓库 `eq100-sr-instrument`，与本项目无关
