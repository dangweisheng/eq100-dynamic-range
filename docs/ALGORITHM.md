# 动态续航算法说明

实现：`app/src/com/dsh/yunduo/overlay/RangeEngine.java`（v0.6.27，代码未改动）

## 一句话

> **动态续航 = 当前可用电量（kWh） ÷ 近 50km 加权电耗（kWh/100km） × 100**

原车/仪表常见的续航是按 SOC 或固定系数线性折算；本项目的“动态”来自车机 App **自己统计近 50km 的实际电耗**，再结合 BMS 当前可用电量计算。

## 输入

| 变量 | 来源 | 说明 |
|---|---|---|
| `energyKwh` | `AVAILABLE_BATTERY_ENERGY`（0x21605132） | 当前可用电量 |
| `odometerKm` | `PERF_ODOMETER`（0x21605138） | 总里程 |
| 功率 | `VEC_CURRENT_VOLTAGE × VEC_INSTANT_CURRENT / 1000` | 仅显示，不参与续航 |
| SOC | `ENERGY_SOC_VALUE`（0x21405018） | 仅能量卡片 SOC 条，不是动态续航输入 |

`REMAIN_ODO`（0x21605044，原车剩余续航）会被读取，但**不用于**动态续航计算。

## 常量

```java
CAPACITY_KWH  = 43.4f;   // kWh，仅用于首次种子（当前实现不直接参与续航除法）
INITIAL_BASELINE = 12.8f; // kWh/100km，首次/样本不足时的初始基线
WINDOW_KM = 50.0f;       // 近 50km 加权窗口
```

`RangeEngine.State.rangeKm` 使用：`s.energyKwh / baseline * 100`（baseline>0 时）。

## 每次 `RangeEngine.update(s)` 的逻辑

### 1. 日期切换

- `todayDate = yyyyMMdd`（本地时区）
- 日期变化时：`todayDist=0`、`todayEnergy=0`；窗口（`winDist`/`winEnergy`）与 baseline 不清零

### 2. 行驶/能耗积分

仅在 `sp` 中已经存在 `last_odo`、`last_energy` 时累计。每来一组新采样（服务主循环约每 1 秒一次）：

```text
dOdo    = odometerKm - last_odo
dEnergy = last_energy - energyKwh
```

- 只有 `0.001 < dOdo < 5`（km）才认为发生了有效行驶，并累计：
  - `todayDist += dOdo`，`winDist += dOdo`
  - 当 `-15 < dEnergy < 15`（kWh）时：
    - `todayEnergy += dEnergy`，`winEnergy += dEnergy`
- 其余情况（停车、充电、异常跳变）不累计
- 电量**上升/回充**（`dEnergy < 0`）会抵消之前的消耗；大于 15kWh 或负得离谱的变化被丢弃
- `todayEnergy`、`winEnergy` 若小于 0 会被夹到 0
- 每次 update 末尾都写回 `last_odo`、`last_energy`；不含 `last_odo` 的首次运行只建立起点

### 3. 50km 窗口的“按比例遗忘”

累计后若 `winDist > 50`：

```text
k = 50 / winDist
winDist = 50
winEnergy *= k
```

这是近 50km 的**近似移动平均**，不是严格逐段 FIFO；实现简单，内存固定。

### 4. 更新基线

```text
if (winDist >= 3 && winEnergy > 0)
    baseline = winEnergy / winDist * 100   // kWh/100km
```

样本不足 3km 时沿用 `baseline` 旧值（首次为 12.8）。

### 5. 计算续航

```text
rangeKm = energyKwh / baseline * 100
```

顶栏显示 `Math.round(rangeKm)` 的整数 km；能量卡片显示整数 km。服务每约 1 秒重新读取并刷新 UI。

## 状态键（SharedPreferences `range_state`）

文件：`/data/user/0/com.dsh.yunduo.overlay/shared_prefs/range_state.xml`

| 键 | 初值 | 含义 |
|---|---|---|
| `capacity_kwh` | 43.4 | 仅记录/种子，目前不直接参与续航 |
| `baseline` | 12.8 | 当前 kWh/100km 基线 |
| `win_dist` | 50.0 | 窗口内里程 |
| `win_energy` | 50×12.8/100 = 6.4 | 窗口内电量变化 |
| `today_date` | 当天 yyyyMMdd | 今日日期 |
| `today_dist` | **70.59375** | 今日累计里程（作者车迁移种子） |
| `today_energy` | **11.1** | 今日累计电耗（作者车迁移种子） |
| `last_odo` | 首次 update 时写入 | 上次总里程 |
| `last_energy` | 首次 update 时写入 | 上次可用电量 |

## ⚠️ 首次种子（作者旧数据）

`RangeEngine` 首次构造时的种子是作者从旧的第三方桌面迁移过来的**个人历史数据**（今天的 70.6km / 11.1kWh 以及 12.8 基线）。这保证作者车首次显示与旧桌面接续，但**对全新用户不是“干净”起点**。

### 重置 / 干净初次启动

推荐直接改源码中的种子，再构建：

- 在 `RangeEngine` 首次种子处把 `today_dist`、`today_energy` 设为 0
- 把 `win_energy` 设为 `50 * 12.8 / 100`（或你预设的基线）
- 可选：调整 `INITIAL_BASELINE`、`CAPACITY_KWH`
- 如需严格首次运行，先删除旧 `range_state` SharedPreferences 再启动

通过 adb（root，已安装环境下）清除旧状态：

```sh
adb shell am force-stop com.dsh.yunduo.overlay
adb shell su -c 'rm -f /data/user/0/com.dsh.yunduo.overlay/shared_prefs/range_state.xml'
adb shell am startservice -n com.dsh.yunduo.overlay/.OverlayService
```

下一次 update 会重新按源码种子创建。

## 已存在的问题 / 限制

- 无设置 UI：总容量、初始基线、重置按钮都未开放
- 50km 按比例遗忘是近似；严格 FIFO 未实现
- 约 1 秒采样；单次行驶很短的 dOdo（<0.001km）不累计（正常行驶不受影响）
- 充电/驻车时电量变化不计入能耗；不统计空调等驻车耗电
- 续航是**估算**；不考虑温度、坡度、空调等的短期修正（只通过实际消耗慢慢反映到 baseline）
- 不读取/不显示 `todayDist`/`todayEnergy`（已存状态但没有 UI）
- 初始电量来自 BMS 的 `AVAILABLE_BATTERY_ENERGY`，与总容量 43.4 的假设不必完全一致
- 这不是安全/续航保证值
