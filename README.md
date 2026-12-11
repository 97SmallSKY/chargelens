# ChargeLens

ChargeLens 是一款专为 Android 设计的本地充电功率监测与充电器横向对比应用。通过系统原生电池广播零轮询实时采集电量、电流、电压、功率与温度，帮助用户用量化数据判断哪款充电器效率更高、温控更好、最适合自己的手机。

---

## 核心特性

- **零轮询极低功耗采集**：完全基于 `ACTION_BATTERY_CHANGED` 粘性广播 + `BroadcastReceiver` 事件驱动，**零 `while(true)` 轮询线程、零 `PARTIAL_WAKE_LOCK`、零 `AlarmManager` 定时唤醒**。
- **后台持续守护（不漏记每次充电）**：默认开启后台静默守护模式，通过 Android 14+ 合规的 `specialUse` 前台服务持续监听系统电池广播；插电瞬间自动创建充电会话记录功率曲线，拔线或充满自动结算落盘并退回低开销待机态（也可在设置页切换为仅单次手动充电模式）。
- **三重节流**：
  - 采样节流：`≥ 3s`（支持设置页选择 3 / 5 / 10 秒）
  - 通知刷新节流：`≥ 10s` 且仅在格式化数值发生变化时静默更新（`IMPORTANCE_LOW` + `setOnlyAlertOnce(true)` + `setSilent(true)` + `setShowWhen(false)`）
  - 数据库写入节流：`≥ 30s` 批量写入 Room，结束会话时立即刷盘确保零样本丢失
- **实时监测页**：精密仪表风格电量进度环、大字号实时功率（一位小数 W）、电流/电压/温度读数、带「估算值」标注的预计充满时间、纯 Jetpack Compose `Canvas` 手绘近 10 分钟功率折线图（无第三方图表库）。
- **记录与对比页**：展示充电器标签、起止时间、时长、电量变化、平均/峰值功率、梯形积分充入能量（`Wh = ∫P dt`）、平均/最高温度；支持任意两条记录并排差值对比、按充电器标签聚合统计、随时修改/补打充电器标签、单条删除/清空全部，以及基于 Android SAF 的无存储权限 CSV 导出。
- **设置页**：后台持续守护开关、系统电池优化白名单快捷入口、通知开关与权限状态、采样间隔切换、°C / °F 单位切换、电池额定容量（mAh）自动检测与手动校准、深色模式跟随系统，以及测量准确度说明。

---

## 构建与运行环境要求

### SDK 与工具链版本
- **Android Studio**：Ladybug / Meerkat 或更高版本（支持 AGP 8.7+ / 9.x）
- **JDK**：11 或 17（项目配置 `JavaVersion.VERSION_11`）
- **Kotlin**：2.x（工程当前锁定 `2.4.21` + KSP）
- **AGP**：`9.1.1`（兼容 8.7+ 现代 Gradle Kotlin DSL）
- **minSdk**：`29`（Android 10）
- **compileSdk / targetSdk**：`36`（完全兼容 Android 15 / API 35 及 Android 14+ `FOREGROUND_SERVICE_SPECIAL_USE` 规范）

### 在 Android Studio 中构建
1. 使用 Android Studio 打开项目根目录（`settings.gradle.kts` 所在目录）。
2. 等待 Gradle 自动同步依赖（项目已移除无关网络/云端依赖，仅保留 Compose、Material 3、Navigation、Room/KSP、DataStore、Coroutines）。
3. 连接真机（Android 10+ 推荐，模拟器上的电池电流值多为固定虚拟值），点击 **Run (`app`)** 即可安装。
4. 运行本地 JVM 单元测试：
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```

---

## 权限说明（最小权限原则）

仅在 `AndroidManifest.xml` 声明以下 3 项权限，**不申请任何存储权限或虚构的电池读取权限**：
- `android.permission.POST_NOTIFICATIONS`（Android 13+ 运行时申请；拒绝时优雅降级，不阻塞应用内监测与记录）
- `android.permission.FOREGROUND_SERVICE`
- `android.permission.FOREGROUND_SERVICE_SPECIAL_USE`（配合 `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" />` 声明）

---

## 已知机型与 Android 电池 API 差异说明

Android 硬件抽象层（Health HAL）在不同厂商内核上的实现存在显著差异，ChargeLens 已在算法层针对以下已知现象做了归一化与兜底：

| 差异类别 | 常见涉及厂商 / 机型 | 具体表现 | ChargeLens 处理策略 |
| :--- | :--- | :--- | :--- |
| **`CURRENT_NOW` 正负号相反** | 部分 **Samsung（三星）、Xiaomi（小米/Redmi）、OnePlus/OPPO、Motorola** 充电时为**正数**，放电为负数；而 **Google Pixel、部分 Sony/ASUS 及 AOSP 机型** 充电时为**负数**，放电为正数（甚至同一品牌不同芯片平台亦可能相反）。 | 直接用符号判断充放电会导致功率显示为负数或方向反转。 | 强制以 `BATTERY_PROPERTY_STATUS` / `EXTRA_STATUS`（`CHARGING / FULL / DISCHARGING`）作为方向唯一真值，电流取绝对值计算功率，并在 UI 独立标注「充电中 / 放电中」。 |
| **`CHARGE_COUNTER` 返回 `-1` 或异常值** | 部分联发科（MediaTek）中低端机型、老款 **Huawei/Honor**、部分 **Vivo/iQOO** 及部分定制 ROM 返回 `-1`、`0`、`Int.MIN_VALUE` 或单位错报。 | 无法直接从电量计库仑计读取剩余微安时（µAh）。 | 自动检测有效性并退化为「`(100 - 当前电量%) × 电池额定容量(mAh) ÷ 平滑电流`」兜底估算；支持优先读取系统 `PowerProfile` 并在设置页手动校准手机额定容量（mAh）。 |
| **`CURRENT_AVERAGE` 不可用或跳变** | 部分厂商未在 Health HAL 实现移动平均电流接口，返回 `Int.MIN_VALUE`、`0` 或滞后数值。 | 平均电流读数失效或与实时值严重偏离。 | 优先使用 API 28+ `BATTERY_PROPERTY_CURRENT_AVERAGE`，并用最近 10 次采样的滑动窗口中位数做交叉校验；偏离过大或不可用时切换中位数；样本不足时展示原始值并标注 `≈`。 |
| **双电芯串联快充电压折算** | 部分 **OPPO VOOC / OnePlus SuperVOOC / Xiaomi 120W / Vivo FlashCharge** 双电芯串联机型。 | 部分内核上报单芯电压（~4.4V）而电流为双芯等效值，或上报串联电压（~8.8V），不同 ROM 口径略有差异。 | 保守遵循 Android 标准 `EXTRA_VOLTAGE (mV) × |CURRENT_NOW| (µA)` 净入池功率口径，避免对未知机型做硬编码倍率猜测导致正常机型读数翻倍。 |
| **息屏与亮屏功率差异** | 全部 Android 设备。 | `BatteryManager` 测得的是**流入电池的净电流**（充电器输入 − 整机屏幕/CPU 耗电）。亮屏使用时会偏低 1–5W。 | 开启后台持续守护并息屏测试可获得最接近真实入池功率的曲线。 |
| **国产 ROM 后台进程限制** | **MIUI / HyperOS、ColorOS、OriginOS、HarmonyOS / MagicOS**。 | 默认“智能省电”策略可能在长时间息屏后冻结或强杀后台服务。 | 设置页提供零权限跳转系统「电池优化设置」快捷入口，建议将 ChargeLens 设为「无限制」以确保不漏记任何一次充电。 |
