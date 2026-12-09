# Stop Planner（GridRestore）

多点线路规划 Android 应用：把多个停靠点排好顺序，再逐站交棒到高德 / 百度 / 腾讯 / 系统导航。

与「多点优路 / youlumap.com」无隶属关系；源码与资源均为原创。

仓库：https://github.com/dennisehugh1-hash/stop-planner

## 日常用法

1. **手动添加**停靠点，或 **导入** CSV / XLSX（可先在 App 内分享「模板 CSV / 模板 XLSX」，表头即标准列）。
2. 多次导入会 **合并到同一列表**；每行可改名称、地址、坐标、备注与 **优先级**。
3. 优先级三档（用户自选）：`最高优先级` / `紧急情况` / `普通优先级`。支持勾选后 **批量改优先级**。
4. 点「按优先级规划路线」：若全是普通优先级 → 按路程优化；若有更高档 → 按工程参数加权（倾向先去高优先级）。
5. 在「路线」页逐站 **导航**、**完成**；可对剩余点再优化。

日常规划与导航交棒 **不需要地图 Key**。Key 仅用于可选的高德驾车矩阵 / 官方路况距离。

未接入任何第三方 AI；不需要 AI Key。

## 打开工程

Android Studio 打开本仓库根目录（JDK 17+），运行 `app`。

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

## 可选：电网情景

设置里可开启「电网情景加权」（默认关）。开启后不改变主列表列，仅在优化时叠加规格中的工程参数；国标时限数字与分级名称不改写。

## 文档

- `docs/使用教程.md` — 面向用户的使用教程

- `docs/reference-app-feature-inventory.md` — 参考产品功能盘点
- `docs/architecture.md` — 架构说明
- `docs/spec/` — 电网情景规格（次要）
- `samples/GridRestore-停靠点模板.csv` / `.xlsx` — 导入模板

## License

源代码按仓库声明使用。
