# 架构

主路径：停靠点列表（含用户三档优先级）→ 启发式优化 → 路线页交棒导航。

| 包 | 职责 |
|---|---|
| `domain` | Stop / StopPriority、RouteOptimizer |
| `data` | SpreadsheetIO（CSV/XLSX 模板与导入合并）、设置 |
| `nav` | 官方地图 URI 交棒 |
| `ui` | 列表 / 路线 / 设置 |

优先级加权为工程参数。全普通 → 路程最短。电网情景仅设置开关。
