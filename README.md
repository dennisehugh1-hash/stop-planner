# GridRestore（电网故障抢修多点路径优化）

原创 Android 应用：多停靠点顺序优化 → 逐站交棒官方导航 → 完成推进。  
面向电网抢修场景，额外提供两个**默认可关**的加权开关（故障等级 / 客户优先级），分值按工程参数配置，**不是国家标准分数**。

本项目**不隶属于**「多点优路 / youlumap.com」。产品形态参考其「优化后逐站导航」交互，源码与资源均为原创实现。

## 功能

- 停靠点增删改、多选、CSV 导入（含故障表字段字典表头）
- 一键优化访问顺序（端侧启发式：最近邻 + 2-opt/relocate；可选高德驾车矩阵）
- 行程列表：每站「导航」「完成」，支持对剩余点再优化
- 设置：默认导航 App（高德 → 百度 → 腾讯 → 系统）、躲避拥堵（需矩阵 API）
- **开关 A** 故障等级加权：`E + T + A_acc`（紧急度 / SLA 迫近 / 事故附加）
- **开关 B** 客户优先级加权：仅 `in_official_list=true` 时计入名录等级 `U`
- 两开关皆关时 = 普通多点路程优化
- 法定到达时限默认 **城区 45 / 农村 90 / 边远 120** 分钟（GB/T 28583-2025），重要用户等级名称（特级/一级/二级/临时性）来自 GB/T 29328-2018

## 打开工程

1. 安装 [Android Studio](https://developer.android.com/studio)（推荐 Ladybug+，JDK 17）
2. **Open** 本仓库根目录
3. 等待 Gradle Sync，连接真机或模拟器，运行 `app`

命令行（需本机已配 `ANDROID_HOME`）：

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

## 地图 Key

1. 到[高德开放平台](https://lbs.amap.com/)注册，创建 **Web 服务** Key（路径规划）
2. 在 App「设置」粘贴 Key 并保存（仅存本机 SharedPreferences）
3. **不要**把 Key 写进仓库或 `local.properties` 后提交

无 Key 时应用仍可用，距离为 **haversine×路网系数近似**，界面会标明「非实时路况」。

导航交棒使用官方 URI 方案（`androidamap://`、`baidumap://`、`qqmap://`、`geo:`），无需把第三方 SDK Key 打进包。

## 求解器说明（诚实选型）

- 当前：纯 Kotlin 启发式，适合班组手机离线/弱网演示与小规模工单
- 未内嵌 Google OR-Tools（Android AAR/JNI 体积与构建成本高）
- 生产建议：后端 OR-Tools / VROOM + 高德/百度矩阵，App 只消费顺序；字段与罚函映射见 `docs/spec/`

## 文档

- `docs/reference-app-feature-inventory.md` — 参考 APK 功能盘点（非源码）
- `docs/architecture.md` — 架构说明
- `docs/spec/` — 实现规格与故障表字段字典
- `samples/demo-fault-table.csv` — 演示导入表

## 验收要点（摘录）

- 未入名录医院即使 `hospital_level=tertiary`，`U=0`
- 用户内部故障不进入优化路线
- 分值可配置且标注工程参数
- 不把工程分值宣传为国家标准

## License

源代码按仓库内声明使用；规范文本版权归原发布机构，仅作实现依据引用。
