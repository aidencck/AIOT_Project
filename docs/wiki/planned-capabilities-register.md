---
status: current
owner: 架构组 / 产研负责人
fact_source: 代码 + aiot-db-migrator/db/migration + scripts/lib/services.json + .trae/status_snapshot.json
updated_at: 2026-12-23
---

# 未落地能力登记册（Planned Capabilities Register）

> 单一登记入口：把散落在 `docs/architecture/`、`docs/product/`、`docs/architecture-deliverables/`、`docs/`（根）等处的**目标态（未落地）能力**收敛为一份可查询清单。
> 落地判定基准（code-truth）= 代码 / `aiot-db-migrator/db/migration` / `docker-compose.yml` / `scripts/lib/services.json`；**本文不臆造未实现能力**。
> 由 `project-doc-agent` 维护：新增规划稿必须在此登记；能力落地后必须从本册**迁出**至 [能力矩阵](capability-matrix.md)。

## 1. 口径与分工

- **状态词表**：`planned`（规划中，代码未落地）/ `in-progress`（部分落地、能力未产品化）/ `superseded`（被同题新版取代）。
- **与能力矩阵的分工**：`capability-matrix` = **已落地（current）**能力唯一登记；本册 = **未落地**能力唯一登记。两者互补、互斥、不重叠。
- **已落地基线（2026-12-22，code-truth）**：8 微服务（gateway/device/auth/home + rule-engine/mqtt-adapter/data-parser/shadow）/ MySQL+Redis+EMQX+Nacos / Redis Stream(ACK+pending+DLQ) / 多租户(tenant 表 + tenant_id 全表 + JWT claim + TenantLineInnerInterceptor) / 遥测持久化(`device_telemetry` + `aiot:stream:telemetry`) / 指令下发闭环(desired→downlink→ack→影子收敛) / Ops 域 MySQL 持久化 / 审计列 / AI 5 表逻辑删除 / 枚举 CHECK / 企微告警通知 / Actuator+Micrometer+Prometheus。

## 2. 未落地能力清单

| # | 能力域 | 能力项 | 状态 | 现状（已落地部分） | 目标态（未落地） | 源文档 |
|---|---|---|---|---|---|---|
| 1 | 时序存储 | TSDB（TDengine/InfluxDB） | `planned` | 遥测已落 MySQL `device_telemetry` | 独立时序库 + 超级表/降采样 | `docs/capacity-plan-1m-devices.md`、`docs/database_architecture.md`、`docs/deployment_and_performance.md` |
| 2 | 实时计算 | Kafka/Flink 流计算 | `planned` | Redis Stream 为当前消息流 | Kafka 总线 + Flink 流处理 | `docs/shadow_event_optimization_design.md`、`docs/architecture_design.md` |
| 3 | 数据平台 | 设备数据中台（冷热分层 / 对象存储 / Mdm-Dwd-Dws-Ads） | `planned` | MySQL 持久化 | 数据中台 + 对象存储(MinIO) + 数仓分层 | `docs/architecture/AIOT_DATA_PLATFORM_BLUEPRINT.md`、`docs/architecture/SMART_DESK_*` |
| 4 | AI 工程 | LLM/RAG/Feedback 最小闭环工程化 | `in-progress` | rule-engine 已有诊断/反馈/案例库骨架；模型走 Ollama | 完整 AI 工程体系（数据→训练→评估→发布） | `docs/architecture/AIOT_MINIMAL_CLOSED_LOOP_*` |
| 5 | AI 训练 | 领域模型微调（QLoRA/SFT） | `planned` | 尚无训练工程 | 7B/8B 领域 SFT + 评估集 | `docs/architecture/AIOT_DOMAIN_MODEL_TRAINING_AND_FINETUNING_PLAN.md` |
| 6 | 边缘 AI | 端侧大模型 + 模拟器统一发布 | `planned` | 无 | 端侧 AI 运行时 + 模拟设备 + 模型发布 | `docs/architecture/AIOT_EDGE_AI_GENERAL_MODEL_AND_SIMULATOR_DELIVERY_PLAN.md` |
| 7 | 运营产品 | Ops 统一控制中心产品面 | `in-progress` | Ops 记录已 MySQL 持久化（`V1_1_17`） | 统一告警/工单/巡检产品面 | `docs/architecture/AIOT_OPS_CONTROL_CENTER_PRODUCT_ARCHITECTURE.md` |
| 8 | 管理后台 | Admin Backoffice M1/M2 | `planned` | M0 最小闭环 | 规则编排 / 审计 / 经营看板 | `docs/product/AIoT_Admin_Backoffice_Roadmap.md`、`docs/product/AIoT_Admin_Backoffice_Version_Iteration_Plan.md` |
| 9 | AI-native 产品 | AI-native M1–M3 | `planned` | M0 蓝图 | 知识反馈闭环 / 半自动执行 | `docs/product/AIoT_AI_Native_Product_Roadmap.md`、`docs/wiki/ai-native-*` |
| 10 | 账户体系 | 联邦 SSO / DID 千万级账户 | `planned` | JWT 单域账户 | 联邦身份 / SSO | `docs/product/AIoT_User_Account_System_Plan.md` |
| 11 | 平台化 | K8s / 服务网格 / 多实例治理 | `planned` | Compose 单节点 | K8s + 网格 + 灰度 | `docs/architecture/microservice-multi-instance-control-and-data-chains-v2.md` |
| 12 | 全球化 | 多地域同构部署 + 出海合规 | `planned` | 单区域 | 美洲/欧洲/亚太三大区 | `docs/architecture/GLOBAL_IOT_END_TO_END_AND_DEPLOYMENT_PLAN.md` |
| 13 | 前端 | 组件测试覆盖（结构债 D6） | `planned` | 12 视图无组件测试 | Vitest 组件测试 | `.trae/status_snapshot.json`（D6） |
| 14 | 模块 | 时序查询 BFF（结构债 D8） | `planned` | 无 | 时序查询 BFF | `.trae/status_snapshot.json`（D8） |
| 15 | 边界 | auth↔home 账号域归属 / shadow 归属（结构债 D2/D3） | `in-progress` | 账号实落 home-service；影子状态机在 device-service | 边界裁决并归位 | `.trae/status_snapshot.json`（D2/D3） |
| 16 | 架构交付 | A03 ToBe / A04 路线 / A06 SLO | `planned` | A02(AsIs)/A08(验收) 已落地 | 蓝图 / 路线 / SLO 定稿 | `docs/architecture-deliverables/` |

## 3. 规划稿清单（源文件已打标）

> 打标口径：§3.1/§3.2/§3.3 所列文件已在文件头写入 frontmatter `status`（值 = 本表分类），可被机器识别。
> 已落地稿（`capability-matrix.md`、`A02_AsIs图册.md`、`A08_*`）标 `status: current`，不在本表登记。

### 3.1 `planned`（纯目标态，无落地组件）— 10 篇

| 文件 | 主题 | 与已落地关系 |
|---|---|---|
| `docs/architecture/AIOT_DATA_PLATFORM_BLUEPRINT.md` | 设备数据中台蓝图 | 目标态，无代码对应 |
| `docs/architecture/AIOT_DOMAIN_MODEL_TRAINING_AND_FINETUNING_PLAN.md` | 领域模型微调计划 | 目标态 |
| `docs/architecture/AIOT_EDGE_AI_GENERAL_MODEL_AND_SIMULATOR_DELIVERY_PLAN.md` | 边缘 AI + 模拟器 | 目标态 |
| `docs/architecture/GLOBAL_IOT_END_TO_END_AND_DEPLOYMENT_PLAN.md` | 全球多地域部署 | 目标态 |
| `docs/architecture/SMART_DESK_DEVICE_ACCESS_DATA_LIFECYCLE.md` | 智能升降桌数据全生命周期 | 目标态 |
| `docs/architecture/SMART_DESK_DEVICE_ACCESS_DATA_TABLE_MODEL.md` | 数据表模型蓝图（Mdm/Dwd/Dws/Ads） | 目标态 |
| `docs/product/AIoT_User_Account_System_Plan.md` | 用户账户体系（联邦 SSO/DID） | 目标态（现状 JWT 单域账号） |
| `docs/architecture-deliverables/A03_ToBe蓝图.md` | 架构 ToBe 蓝图 | 目标态 |
| `docs/architecture-deliverables/A04_演进路线与里程碑.md` | 演进路线 | 目标态 |
| `docs/architecture-deliverables/A06_质量预算与SLO.md` | 质量预算与 SLO | 目标态（模板待填） |

### 3.2 `in-progress`（现状 + 规划混合）— 21 篇

| 文件 | 混合说明 |
|---|---|
| `docs/architecture/AIOT_MINIMAL_CLOSED_LOOP_AI_ENGINEERING_AND_APPLICATION_DELIVERY_PLAN.md` | AI 工程化底座部分骨架已落地（在途） |
| `docs/architecture/AIOT_MINIMAL_CLOSED_LOOP_AI_LEARNING_SYSTEM.md` | 学习闭环部分骨架已落地（在途） |
| `docs/architecture/AIOT_OPS_CONTROL_CENTER_PRODUCT_ARCHITECTURE.md` | Ops 持久化已落地，产品面未成型 |
| `docs/product/AIoT_AI_Native_Product_Roadmap.md` | M0 蓝图已落，M1–M3 规划 |
| `docs/product/AIoT_Admin_Backoffice_Roadmap.md` | M0 最小闭环已落，M1–M2 规划 |
| `docs/product/AIoT_Admin_Backoffice_Version_Iteration_Plan.md` | M0 已落，后续版本规划 |
| `docs/architecture/AIOT_ADMIN_WEB_LANDING.md` | 前端边界已落，`aiot-ops-service` 拆分未落 |
| `docs/architecture/AIOT_AI_SYSTEM_ARCHITECTURE.md` | 现状 + 训练/评估层规划 |
| `docs/architecture/AIOT_GOVERNANCE_AND_RISK_CONTROL_SYSTEM.md` | 现状 + 多租户/黑名单治理未完整落地 |
| `docs/architecture/AIOT_PRODUCT_SYSTEMS_AND_CYBERNETICS_ANALYSIS.md` | 控制闭环已成型，学习闭环薄弱 |
| `docs/architecture/AIOT_THREE_HIGH_ARCHITECTURE_SYSTEM.md` | 四面解耦终局结构（未落） |
| `docs/architecture/API_ENGINEERING_REMEDIATION_WORKPACK.md` | API 工程化缺口清单 |
| `docs/architecture/DEVICE_FULL_LIFECYCLE_DATA_SYSTEM.md` | 现有链路 + 时序/对象存储扩展层 |
| `docs/architecture/HARDWARE_DEVICE_ACCESS_LIFECYCLE_DATA_STANDARD.md` | L1–L3 骨架已落，L4 未补 |
| `docs/architecture/microservice-communication-governance.md` | 现状快照 + 债务收敛路线 |
| `docs/architecture/microservice-multi-instance-control-and-data-chains-v2.md` | 多实例治理基线（部分落地） |
| `docs/product/ADMIN_BACKOFFICE_EXECUTION_PLAN.md` | M0 闭环 + 后续可运行化 |
| `docs/product/AIOT_PRODUCT_LOGIC_ACCEPTANCE_AND_REMEDIATION.md` | 验收 + 整改（含 P0 卡口）；状态 `review-pending` |
| `docs/architecture-deliverables/A01_架构总纲.md` | 现状 + 终局能力 |
| `docs/architecture-deliverables/A05_ADR决策集.md` | ADR 建议清单（真实决策见 `docs/adr/`） |
| `docs/architecture-deliverables/A07_治理门禁清单.md` | 门禁清单（部分已接线 CI） |

### 3.3 `superseded`（被同题新版取代）

| 文件 | 取代者 | 说明 |
|---|---|---|
| `docs/architecture/microservice-multi-instance-control-and-data-chains.md` | `...-v2.md` | v2 为可执行交付版 |
| `docs/architecture/SMART_DESK_DEVICE_ACCESS_DATA_LIFECYCLE_REFINED.md` | `SMART_DESK_DEVICE_ACCESS_DATA_LIFECYCLE.md` | **命名顺序 [待核实]**：REFINED 正文自称"梳理版"，与无后缀版先后关系需人工确认 |

## 4. 重复稿归并处置

| 冗余稿 | 保留稿（canonical） | 处置 |
|---|---|---|
| `docs/architecture/microservice-multi-instance-control-and-data-chains.md` | `...-v2.md` | 标记 superseded，保留留痕 |
| `docs/wiki/2026Q3-technology-roadmap-v1.0.0.md` | `docs/wiki/2026Q3-technology-roadmap-v1.1.0.md` | v1.0.0 已 `archived` |
| `docs/architecture/SMART_DESK_DEVICE_ACCESS_DATA_LIFECYCLE_REFINED.md` | `SMART_DESK_DEVICE_ACCESS_DATA_LIFECYCLE.md`（[待核实]） | 标记 superseded |
| `docs/architecture-deliverables/A08_验收报告模板.md` | `docs/architecture-deliverables/A08_整体验收报告_2026-12-22.md` | 模板 vs 实例，均保留 |

## 5. 机器锚点与失效判据

- **已接线锚点**：
  - `scripts/check_code_doc_drift.sh`（D2 服务表 / D3 成熟度 / D4 职责）保证 [能力矩阵](capability-matrix.md) 与 `scripts/lib/services.json`(SSOT) 不漂移。
  - `scripts/sync_wiki.sh --check` 保证本册 wiki 镜像无 MISS / LINK-DRIFT。
- **缺口（TODO，未接线即视为纸面登记）**：本册与 `docs/architecture/`、`docs/architecture-deliverables/`、`docs/product/` 规划稿尚**无机检**。源文件已于 2026-12-23 打标（frontmatter `status`），故建议补 `scripts/check_planned_register.sh`：谓词 = 本册 §3 列出的每个文件存在 ∧ 文件头 `status` ∈ {planned,in-progress,superseded} ∧ 与本册分类一致；失效判据 = 任一缺失/不一致即 RC=1。在接线前，本册状态以人工维护为准。

## 6. 变更记录

| 日期 | 变更 | 说明 |
|---|---|---|
| 2026-12-23 | 初始建立 | 由 `project-doc-agent` 收敛 U1–U4 未落地内容；同步 16 项能力、16 篇 planned、15 篇 mixed、2 篇 superseded |
| 2026-12-23 | 源文件打标 | 33 篇规划稿写入 frontmatter `status`（10 planned / 21 in-progress / 2 superseded）；A02/A08 标 `current`；本册 §3 分类与实际标签对齐 |
