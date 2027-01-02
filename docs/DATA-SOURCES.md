# 数据来源、权限与单位

实现：`app/src/com/dsh/yunduo/overlay/CarReader.java`。所有数据都通过原车 `CarPropertyManager.getProperty()` **只读**获得。

## 使用的车辆属性

| 显示名 | Android 属性名 | ID | 原始单位/类型 | 使用方式 |
|---|---|---|---|---|
| 动力电池电压 | `VEC_CURRENT_VOLTAGE` | `0x21605057` | float，V | PWR = V×A/1000 |
| 瞬时电流 | `VEC_INSTANT_CURRENT` | `0x21605058` | float，A | 同上 |
| 12V 电池电压 | `BATTERAY_VOLTAGE`（原拼写如此） | `0x21405156` | int，mV | `/1000f` → V |
| 可用电量 | `AVAILABLE_BATTERY_ENERGY` | `0x21605132` | float，kWh | 动态续航的分子；能量卡片 |
| BMS SOC | `ENERGY_SOC_VALUE` | `0x21405018` | float，% | 能量卡片 SOC 文本与条；失败时估算/显示 |
| 总里程 | `PERF_ODOMETER` | `0x21605138` | float，km | 今日里程、50km 回退窗口积分 |
| 原车剩余续航 | `REMAIN_ODO` | `0x21605044` | float，raw | **只读取，不参与动态续航** |
| 车速 | `CAR_SPEED` | `0x21405019` | int | 快照中有值；当前 UI 不用 |
| 档位 | `CURRENT_GEAR` | `0x21405021` | int | 快照中有值；当前 UI 不用 |

另有诊断用途的温度/HVAC 属性（`ENV_TEMPERATURE` 等）在 `CarReader.probeTemperatures()` 中定义，不参与本项目的续航显示。

## 百公里电耗来源（v0.6.28：车机设置里的平均电耗）

动态续航的主基线不再用车辆属性，而是用**设置 App 的能量中心数据**：

- 设置 App：`com.sgmw.lingos.setting`（`/system/priv-app/SGMWSetting/SGMWSetting.apk`）
- Room DB：`/data/user/0/com.sgmw.lingos.setting/databases/energycenter`
- 表：`Point(x REAL 里程, y REAL 电耗, total_y REAL, time INTEGER)`
- 设置页「能量中心 → 平均电耗」= `ChargeVm.loadEnergyDatas()` → `PointDao.getLast20kmPoints(20)` → `LineChart` 对 `Point.y` 求和 ÷ 点数（近 20km），显示 2 位小数
- 本车 2027-01-02：同一 SQL 算得 `avg(y)=12.0890179881721` → 设置页显示 `12.09`

插件不能直接读这个 DB（DB 属 `system:system` 0660，插件 UID 10041），因此：

- root helper [extras/energy_watch.sh](../extras/energy_watch.sh) 每 2 秒执行：
  ```sql
  SELECT avg(y) FROM Point WHERE x >= (SELECT max(x) FROM Point)-20;
  ```
  并 `settings put global dsh_energy_avg_kwh100 "<value>"`
- 插件只读 `Settings.Global` 的字符串 `dsh_energy_avg_kwh100`，有效范围 `0 < v < 100`；读不到时回退 50km 加权自算
- 详细链路、回退算法、限制见 [ALGORITHM.md](ALGORITHM.md)

## 权限

`AndroidManifest.xml` 申请的权限包括：

- `SYSTEM_ALERT_WINDOW`（悬浮窗）
- `FOREGROUND_SERVICE`（前台服务）
- `RECEIVE_BOOT_COMPLETED`（开机启动）
- `WRITE_SECURE_SETTINGS`（写入 `sys.sgmw.statusbar_state`）
- `android.car.permission.CAR_INFO` / `CAR_ENERGY_PORTS` / `CAR_POWERTRAIN` / `CAR_ENERGY` / `CAR_SPEED` / `CAR_MILEAGE` / `CAR_VENDOR_EXTENSION` / `CAR_DRIVING_STATE` / `CAR_EXTERIOR_ENVIRONMENT`

其中 `CAR_VENDOR_EXTENSION`、`CAR_MILEAGE` 等属于 `signature|privileged` 权限，普通安装无法通过 `pm grant` 获得；所以必须按 [INSTALL.md](INSTALL.md) 作为**系统特权应用**安装，并在 `privapp-permissions` 白名单中列名：

```xml
<privapp-permissions package="com.dsh.yunduo.overlay">
    <permission name="android.car.permission.CAR_MILEAGE" />
    <permission name="android.car.permission.CAR_VENDOR_EXTENSION" />
    <permission name="android.car.permission.CAR_DRIVING_STATE" />
    <permission name="android.permission.WRITE_SECURE_SETTINGS" />
</privapp-permissions>
```

见 `app/system/privapp-permissions-dsh-yunduo.xml`。

## 为什么用反射

`CarReader` 不 import `android.car.*`，而是用 Java 反射：

- 避免编译期依赖各家不完整的 `android.car.jar`
- 在运行时寻找 `android.car.Car` 及 `CarPropertyManager` 并调用
- 建立连接必须调用 `car.connect()`，且传入非 null 的 `ServiceConnection`（某个 SDK 会直接解引用）
- 任何属性不存在/权限不足都会抛异常；`OverlayService` 会重连/重试，UI 显示异常时先查 logcat 的 `DSH_YUNDUO` 日志

## 单位/边界

- `BATTERAY_VOLTAGE` 的低压值必须先 `/1000`；不要把它与动力电池 `VEC_CURRENT_VOLTAGE` 混淆
- `AVAILABLE_BATTERY_ENERGY` 为 BMS 可用电量，不等同于 SOC×固定容量（但接近）
- `REMAIN_ODO` 是原车估算；**我们不用它**，这也是动态续航和仪表原车续航会不同的原因
- 动态续航公式、窗口和初始值见 [ALGORITHM.md](ALGORITHM.md)

## 只读边界

`CarReader` 没有任何 `setProperty`/车控写接口。应用只写：

- `Settings.Global "sys.sgmw.statusbar_state" = 0`（隐藏原厂语音提示气泡；`OverlayService.suppressVoiceTips()`，需要 `WRITE_SECURE_SETTINGS`）
- 自己的 `SharedPreferences("range_state")`

`dsh_energy_avg_kwh100`（`energy_watch.sh`，从设置 App 的 DB 读平均电耗）、`dsh_topbar_text_white`（Frida）与 `dsh_theme_statusbar_dark`（`theme_watch.sh`）由配套 root 脚本写入，**应用只读**。

插件**没有**写入车辆控制，也不改设置 App 的 DB；`energy_watch.sh` 只读该 DB 并写一个 `dsh_*` 的 `Settings.Global` 键。

## 向其它车型移植

必须先确认：

1. 该车型的 vendor 属性 ID/名称/单位是否相同（本车为 spm8666p2_64_car 宝骏云朵 EQ100）
2. 是否允许作为系统特权应用安装并拿到 car vendor 权限
3. 顶栏布局/分辨率/分屏边界是否相同（见 [LAYOUT.md](LAYOUT.md)）
4. 原车 CarService 属性是 BMS 可用电量还是仅 SOC；如果是 SOC，本算法不能直接套用
5. 设置 App 的能源平均电耗是否仍是 `com.sgmw.lingos.setting` 的 `energycenter` DB / `Point` 表（不同版本/OEM 可能不同）；不是同一结构时需要适配 `energy_watch.sh`，否则会回退 50km

不要在不熟悉的车型上直接安装或套用 root 脚本。
