# ADR-0007：数据域能力冻结为 planned（退出交付门禁）

| 项 | 内容 |
|---|---|
| 状态 | 已接受 |
| 日期 | 2026-12-22 |
| 决策人 | 架构治理（TL / 产品） |
| 关联风险 | 见 `.trae/knowledge/known-risks.md` D5（遥测持久化/事件分流缺失） |
| 关联需求/PR | `.trae/governance/capability-register.json`（telemetry-rule-pipeline / device-shadow-product / mqtt-adapter-product / data-parser-product） |
| 取代/被取代 | 无 |

## 背景与问题

现状（决策前）：数据域 4 项能力在 `.trae/governance/capability-register.json` 中均 `must_have=false` 且 `closed=false`，长期未闭环：

- `telemetry-rule-pipeline`（遥测解析与规则触发链路 MQTT → 解析 → 规则 → 告警）：`why_open=数据域整体未交付（无 TSDB 落地）`。
- `device-shadow-product`（独立影子服务产品化）：`why_open=影子域接口与完整业务闭环仍在演进`，`tasks=[]`。
- `mqtt-adapter-product`（独立 MQTT 消息适配产品化）：`why_open=模块存在（可运行冒烟），场景能力待补齐`。
- `data-parser-product`（Payload 解析引擎产品化）：`why_open=模块存在，物模型解析策略待补齐`。

冲突点：4 项能力**既不闭环、也未显式声明退出交付**——`must_have=false` 使其不计入交付门禁分母，但缺 `planned` 标记与目标态说明，形成「既不闭环也不声明」的口径模糊：既无法机读判定其交付状态，也无法向外部说明「这是 Roadmap 目标态而非当前欠交付」。

不决策的代价：交付门禁口径不收敛（数据域与事务/指令域混在同一分母下无法机械判定），Roadmap 目标态与技术现状无留痕，产品声明与技术证据持续脱节。

证据引用：`.trae/governance/capability-register.json`（4 项能力 `must_have/closed/why_open`）；`.trae/knowledge/known-risks.md` D5（遥测持久化已落地 `device_telemetry` 表 + `aiot:stream:telemetry` 独立流，但数据域整体仍未交付，无 TSDB 落地）。

## 决策

**数据域 4 项能力冻结为 `planned`：在注册表保留条目并显式标注 `planned=true` 与 `why_open` 说明（`must_have=false`），显式退出当前交付门禁分母；作为 Roadmap 目标态，不阻断当前「单客户私有化 / PoC」交付。**

- 交付门禁聚焦：当前交付只需闭环事务域与指令域，数据域不计入 `capability_closure_rate` 分母的必备集。
- 目标态留痕：`planned=true` + `why_open` 使「未交付」成为可机读的显式声明而非默认缺省。
- 不阻断交付：`must_have=false` 维持现状，冻结仅补「口径声明」，不改交付判定结果。

**复审触发条件**：数据报表或时序分析需求立项，或 TSDB 选型启动——此时须以新 ADR 取代本文并将对应能力重新提升为 `must_have`。

## 备选方案

| 方案 | 说明 | 成本 | 风险 | 结论 |
|---|---|---|---|---|
| A（采纳） | 冻结为 `planned`（保留条目 + `planned=true` + `why_open` + `must_have=false`） | 低 | 需以复审触发条件收敛，避免长期悬挂 | 采纳：口径显式且可机读，交付门禁聚焦，Roadmap 目标态留痕 |
| B | 维持 `must_have` 并阻塞交付直至闭环 | 高 | 无 TSDB 底座，将阻塞当前可交付最小集，交付门禁无法收敛 | 否决：与「单客户私有化 / PoC」交付定位相悖 |
| C | 从注册表整条删除 | 低 | 丢失 Roadmap 目标态与技术现状留痕，口径回退到散文声明 | 否决：删除后无法追溯「为何不做」，即熵增 |

## 影响面

| 维度 | 影响 | 需同步项 |
|---|---|---|
| 表结构 | 无 | — |
| 服务职责 | 无（服务仍可运行，仅产品化交付状态声明变更） | `.trae/knowledge/architecture-map.md` §1 + `scripts/lib/services.json`（本次无变更） |
| 路由/接口 | 无 | — |
| 事件/DTO | 无 | — |
| 前端 | 无 | — |
| 能力注册表 | 4 项能力显式 `planned=true` + `why_open`；退出交付门禁分母 | `.trae/governance/capability-register.json` |

**后果（Consequences）**：
- 正：交付门禁聚焦事务域与指令域，消除「既不闭环也不声明」的口径模糊，`capability_closure_rate` 可机械判定。
- 负：数据报表 / 时序分析能力延后，数据域产品化需待复审触发条件成立后重新立项。

## 落地子任务拆分

1. `.trae/governance/capability-register.json`：对 4 项数据域能力标注 `planned=true` 并补齐 `why_open`（一致性锚点保持）。验收：JSON 合法且 4 项均含 `planned=true`。
2. 边界类留痕：本 ADR。验收：`bash scripts/check_adr_gate.sh` rc=0（或 SKIP）。
3. 门禁回归：`bash scripts/check_capability_closure.sh` 不因冻结产生漂移。验收：rc=0。

## 回滚策略

- 解冻：将复审触发条件成立后的能力重新置 `planned=false` 并提升为 `must_have=true`，纳入交付门禁分母；以新 ADR 取代本文（保留取代链，不改写历史）。
- 注册表回滚：还原 4 项能力的 `planned`/`why_open` 字段至决策前形态，行为等价于未引入（无代码/库改动，无需发版）。
