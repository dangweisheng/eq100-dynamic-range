# 百公里电耗与动态续航算法

实现：`app/src/com/dsh/yunduo/overlay/RangeEngine.java`、`OverlayService.java`、`extras/energy_watch.sh`（v0.6.28）

## 一句话

> **动态续航 = 当前可用电量（kWh） ÷ 车机设置「平均电耗」（kWh/100km） × 100**

v0.6.28 起，百公里电耗**优先取车机设置里的平均电耗**（设置 → 能量中心 的「平均电耗」，按近 20km 的点平均，显示两位小数）。只有在读不到该设置值时，才回退到旧的 50km 加权自算基线。

## 主数据链路（v0.6.28）

```text
车机设置 App (com.sgmw.lingos.setting)
  └─ Room DB:  /data/user/0/com.sgmw.lingos.setting/databases/energycenter
       └─ 表 Point（x=里程, y=电耗, total_y, time）
  └─ EnergyCenterFragment
       └─ ChargeVm.loadEnergyDatas()
            └─ PointDao.getLast20kmPoints(20)
                 SQL: SELECT * FROM Point
                      WHERE x >= (SELECT max(x) FROM Point)-20
                      ORDER BY x DESC
            └─ LineChart.setPoints() → mAverage = sum(Point.y) / count
            └─ EventBus EnergyCenterEvent(type=10, fValue=mAverage)
            └─ 页面「平均电耗」= MathUtil.getBigDecimalNumber(2, mAverage)
               → 当前车显示 12.09 kWh/100km

root helper：extras/energy_watch.sh（每 2 秒）
  └─ /system/bin/sqlite3 $DB "SELECT avg(y) FROM Point
       WHERE x >= (SELECT max(x) FROM Point)-20;"
  └─ settings put global dsh_energy_avg_kwh100="12.0890179881721"

YunduoOverlay（每秒）
  └─ Settings.Global.getString("dsh_energy_avg_kwh100")
  └─ 有效（0 < v < 100）→ 作为 baselineKwh100 / 百公里电耗
  └─ rangeKm = energyKwh / baselineKwh100 * 100
  └─ 能量卡片显示 String.format("%.2f", baselineKwh100)
```

### 为什么需要 root helper

- 设置 App 的 `energycenter` DB 属于 `system:system`、权限 `0660`；`com.dsh.yunduo.overlay` 的 UID 是 10041，**不能直接读**。
- 所以新增 `extras/energy_watch.sh`（init 服务 `dsh_energy_watch`，root）：用 `sqlite3` 读同一个 DB、按设置页同样的 SQL 取平均，写入 `Settings.Global dsh_energy_avg_kwh100`。
- App 不再自己读 DB，只读这个 `Settings.Global` 键；helper 没装/DB 路径变了/无有效值时回退旧算法。
- helper 每 2 秒查询；`settings put` 的值在重启后仍保留，开机后会继续更新。

### 本车实测（2027-01-02）

- 设置 DB 按上面 SQL 算：`avg(y) = 12.0890179881721` → 设置页显示 **12.09**
- `dsh_energy_watch=running`，键 `dsh_energy_avg_kwh100 = 12.0890179881721`
- App 日志：`baseline 12.0890[settings]`，`40.7kWh / 12.089 × 100 = 337km`
- 旧 v0.6.27（纯 50km 自算）当时 `baseline=7.123` → 同电量约 571km（明显偏高/不准）

## 回退路径：旧 50km 加权基线（保留）

`RangeEngine` 里原来的实现还在，只在 `dsh_energy_avg_kwh100` 缺失/无效（≤0 或 ≥100）时使用：

- 输入：`AVAILABLE_BATTERY_ENERGY`（kWh）、`PERF_ODOMETER`（km）
- `WINDOW_KM = 50.0`
- 若 `0.001 < dOdo < 5`：`todayDist/winDist` 加 `dOdo`；若 `-15 < dEnergy < 15`：`todayEnergy/winEnergy` 加 `dEnergy`
- `winDist > 50` 时按 `k = 50/winDist` 等比遗忘
- `winDist >= 3 && winEnergy > 0` 时 `baseline = winEnergy / winDist * 100`
- 回退的 `baseline` 会存在 `SharedPreferences("range_state")` 的 `baseline` 键；只用于“没有设置值”时

`OverlayService` 的日志会标明来源：`baseline 12.0890[settings]` 或 `baseline 7.1234[50km-fallback]`。

## 显示与精度

- 设置页的「平均电耗」显示 `%.2f`；插件能量卡片也用 `%.2f`（v0.6.28 改）
- 续航计算使用原始 `avg(y)`（未四舍五入，如 12.089017988...）；显示值四舍五入到 12.09，可能和用 12.09 直除有 <0.1km 的差异
- 顶栏仍只显示续航/电量/功率/12V；百公里电耗只在能量卡片和日志里

## 状态键

`SharedPreferences("range_state")`（`/data/user/0/com.dsh.yunduo.overlay/shared_prefs/range_state.xml`）：

| 键 | 初值 | 含义 |
|---|---|---|
| `capacity_kwh` | 43.4 | 仅记录/种子，不直接参与续航 |
| `baseline` | 12.8 | **仅内部 50km 回退**基线（kWh/100km） |
| `win_dist` | 50.0 | 回退窗口里程 |
| `win_energy` | 6.4 | 回退窗口电量变化 |
| `today_date` | 当天 yyyyMMdd | 今日日期 |
| `today_dist` | 70.59375 | 今日累计里程（作者车迁移种子） |
| `today_energy` | 11.1 | 今日累计电耗（作者车迁移种子） |
| `last_odo` / `last_energy` | 首次 update 写入 | 上次总里程 / 可用电量 |

`Settings.Global` 外部键：

| 键 | 来源 | 含义 |
|---|---|---|
| `dsh_energy_avg_kwh100` | `extras/energy_watch.sh`（root） | 设置 App 近 20km 平均电耗，插件主基线 |
| `sys.sgmw.statusbar_state` | 插件写 0 | 隐藏原厂语音气泡 |
| `dsh_topbar_text_white` / `dsh_theme_statusbar_dark` | Frida / `theme_watch.sh` | 顶栏字色 |

## 初始种子 / 重置

`RangeEngine` 首次构造时仍会写入作者旧车的迁移种子（`today_dist=70.59375`、`today_energy=11.1`、`baseline=12.8` 等）。这些只影响“今日统计/50km 回退”，不会再覆盖设置里的平均电耗。  
要干净初次启动，可在首次安装前改源码常量、或删掉 `range_state.xml`（见旧版说明/`adb shell su -c 'rm -f /data/user/0/com.dsh.yunduo.overlay/shared_prefs/range_state.xml'`）；删除后**设置值仍作为主基线**。

## 限制

- 设置平均电耗依赖设置 App 的 `energycenter` DB（路径/表结构可能随 OTA 改变）以及 root helper；没有 helper 时自动回退 50km，数值会不同
- 设置页的平均电耗本身是“近 20km 点平均”，不是全行程/长期平均；短时波动/空调/温度等仍会影响实际续航
- helper 每 2 秒轮询，设置变化最多延迟约 2 秒；WAL 模式下可能有一点点延迟
- 若设置 App 没有新点、DB 被清空或正在写入，helper 可能短暂读不到 → 保留上一次值，App 继续使用上一次可用值
- 若设置值异常（≤0 或 ≥100），App 回退 50km 自算（日志标记 `[50km-fallback]`）
- 无设置界面：总容量、回退窗口等仍是源码常量
- 动态续航仍是估算；不是安全/续航保证值
