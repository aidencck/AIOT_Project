---
status: current
doc_type: 用户旅程地图（User Journey Map）
owner: 产品负责人
fact_source: .trae/governance/user-journey-register.json + .trae/governance/user-task-register.json + .trae/governance/capability-register.json + docs/product/PRODUCT_STRATEGY_PRD.md
metric_ssot: .trae/status_snapshot.json#journey_stage_completion_rate
updated_at: 2026-12-23
---

# AIOT Cloud 用户旅程地图（User Journey Map）

> **本文件定位**：**投影层（L2）**，唯一事实源（SSOT）为 `.trae/governance/user-journey-register.json`。本文件只做**单向下行引用**，禁复制成第二事实源；门禁口径 SSOT 为 `.trae/governance/gates.json → user_journey_closure`。
> **一句话**：把「用户从触发到结果是否端到端走通」从散文降维成**可判定事实**——旅程 = 角色端到端主线（persona-first），拆阶段，每阶段绑定「用户任务 ∧ 产品能力 → 阶段级功能验收」。
> **声线**：克制、以证据说话；禁模糊词。

---

## 1. 三层正交模型（能力 / 用户任务 / 用户旅程）

三个 SSOT 同级正交，回答不同问题，缺一层即失真：

| 层 | SSOT | 度量字段 | 回答 | 粒度 |
|---|---|---|---|---|
| 产品可交付单元 | `capability-register.json` | `capability_closure` | 平台**能交付什么** | 11 条能力 |
| 用户可完成动作 | `user-task-register.json` | `user_task_closure` | 用户**能做什么** | 100 条任务 / 9 域 |
| 角色端到端主线 | `user-journey-register.json` | `journey_stage_completion_rate` | 用户**能否端到端走通** | 3 主线 / 20 阶段 |

**降维关系**：`旅程 → 阶段 → (用户任务 ∧ 产品能力) → 阶段级功能验收`。阶段是最小可验收单元：其 `status=complete` **必**蕴含所绑用户任务全 `complete` 且所绑能力全 `closed`（由门禁 J5 强制）。

```
用户旅程（persona-first）
  └─ 阶段（stage，含阶段级功能验收）
       ├─ → 用户任务（user-task-register id）  [用户能做什么]
       └─ → 产品能力（capability-register id） [平台能交付什么]
             └─ 功能验收（canonical 谓词 + 度量 + 阈值 + 复现命令）
```

---

## 2. 旅程总览（3 主线 / 20 阶段）

| 旅程 | persona | 阶段数 | complete | partial | frozen | 目标 |
|---|---|---|---|---|---|---|
| `JOURNEY-END-USER` | 终端用户 | 7 | 6 | 0 | 1 | 注册 → 控制家中设备且看到执行回执的端到端体验闭环 |
| `JOURNEY-TENANT-ADMIN` | 租户管理员 | 3 | 2 | 1 | 0 | 租户开通 → 成员治理 → 用量计量的多租户运营闭环 |
| `JOURNEY-OPS` | 运维 | 10 | 10 | 0 | 0 | 工作台 → 设备/告警/工单/死信/AI 治理的运维端到端闭环 |

**实测度量**：`journey_stage_completion_rate = 0.9474`（18 / 19 非 frozen 阶段）；用户任务覆盖 **98/98（非 frozen）**；`must_have` 能力锚定 **4/4**；门禁 6 维 **NO DRIFT**（`bash scripts/check_user_journey_closure.sh`，rc=0）。

---

## 3. 旅程一 · 终端用户体验闭环（`JOURNEY-END-USER` · end-user）

> 目标：从注册到用手机控制家中设备并看到执行回执的端到端体验闭环。

| 阶段 | 名称 | 关键用户任务 | 锚定能力 | 状态 | 阶段级功能验收（谓词 / 度量 / 命令） |
|---|---|---|---|---|---|
| J1-S1 | 账号注册与登录 | ACC-01, ACC-02 | user-home-rbac | complete | 注册/登录全链路 e2e / `e2e_service_communication_pass` / `test_service_communication.sh` |
| J1-S2 | 家庭空间搭建（家庭/房间 CRUD） | HOME-01..05, 11..14 | user-home-rbac | complete | 房主家庭/房间 CRUD 且跨域越权被拦 / e2e / `test_service_communication.sh` |
| J1-S3 | 家庭成员与家庭角色鉴权 | HOME-06..10 | user-home-rbac | complete | 成员增删改角色 + 权限校验生效 / e2e / `test_service_communication.sh` |
| J1-S4 | 个人资料与账号安全 | ACC-03..06 | user-home-rbac | complete | 资料改密注销 + AccountProfileView 单测 / e2e / `test_service_communication.sh` |
| J1-S5 | 设备配网接入（令牌→凭证→EMQX 上线） | DEV-02..06 | device-lifecycle, device-access-auth | complete | 配网换证 + EMQX Auth 上线 + 上下线回执入库 / `e2e_provision_webhook_pass` / `test_provision_and_webhook.sh` |
| J1-S6 | 设备控制闭环（desired→downlink→ack→收敛） | CMD-01, CMD-02 | command-control-loop | complete | 并发下发拿到执行回执且影子收敛 / `e2e_command_loop_concurrency_pass` / `test_command_loop_concurrency.sh` |
| J1-S8 | 数据权利（数据主体删除 / 数据可携带） | ACC-19, ACC-20 | user-home-rbac | complete | DSAR 删除 + 个人数据导出 / `e2e_service_communication_pass` / `test_service_communication.sh` |
| J1-S7 | 遥测数据回流 | TELE-01, TELE-02 | — | **frozen** | 遥测持久化 + 独立流可运行冒烟 / `mqtt_data_parser_loop_pass` / `test_mqtt_data_parser_loop.sh` |

**J1-S7 冻结依据**：数据域整体冻结为 planned（无 TSDB 底座），退出当前交付门禁分母，见 `docs/adr/0007-data-plane-freeze.md`；`frozen_ref = telemetry-rule-pipeline`。

---

## 4. 旅程二 · 租户管理员商业化运营闭环（`JOURNEY-TENANT-ADMIN` · tenant-admin）

> 目标：从租户开通到成员治理与用量计量的多租户运营闭环。

| 阶段 | 名称 | 关键用户任务 | 锚定能力 | 状态 | 阶段级功能验收 |
|---|---|---|---|---|---|
| J2-S1 | 租户生命周期管理 | ACC-07..11 | multi-tenant-isolation | complete | 租户 CRUD 可用 + 跨租户越权 100% 拦 / e2e / `test_service_communication.sh` |
| J2-S2 | 租户上下文切换与成员治理 | ACC-12..16 | multi-tenant-isolation | complete | 切换上下文后成员 CRUD 受 tenant_id 强制隔离 / e2e / `test_service_communication.sh` |
| J2-S3 | 租户自助开通与用量计量 | ACC-17, ACC-18 | commercial-metering | complete | 用量/套餐/配额表 + MeteringService + BillingService 账单端点自检 / `metering_check_pass` / `check_metering.sh` |

**J2-S3 说明**：计量底座（用量/套餐/配额 + `MeteringService`）+ 计费定价/账单结算（`BillingService` / `GET /api/v1/tenants/{tenantId}/billing`）+ 租户自助开通前后端均已落地，能力 `commercial-metering` closed，阶段级验收 `check_metering.sh` rc=0。

---

## 5. 旅程三 · 运维闭环运营旅程（`JOURNEY-OPS` · ops-operator）

> 目标：从工作台概览到设备/告警/工单/死信/AI 治理的运维端到端闭环。

| 阶段 | 名称 | 关键用户任务 | 锚定能力 | 状态 | 阶段级功能验收 |
|---|---|---|---|---|---|
| J3-S1 | 运维工作台与总览 | OPS-01/02/04/10, DEV-01 | — | complete | 工作台与管理页可达 + 端点 200 / `user_task_closure_pass` / `check_user_task_closure.sh` |
| J3-S2 | 产品与设备主数据管理 | DEV-07..20 | device-lifecycle | complete | 产品/设备/影子 CRUD 全链路 / `e2e_device_lifecycle_pass` / `test_full_user_device_lifecycle.sh` |
| J3-S3 | 固件与 OTA 升级运维 | DEV-21..27, OPS-03/05 | — | complete | 固件包与 OTA 任务全生命周期 + 台账分页 / e2e / `test_full_user_device_lifecycle.sh` |
| J3-S4 | 告警处置 | ALERT-01..03 | alert-notification | complete | 规则命中→通知派发可达→≥1 通道 / `alert_delivery_chain`(=6/6) / `check_alert_delivery.sh` |
| J3-S5 | 工单闭环（认领→处置→SLA） | OPS-11..14 | — | complete | 工单认领/处置/SLA 检查 + 前端入口 / `user_task_closure_pass` / `check_user_task_closure.sh` |
| J3-S6 | 死信队列运维（查看/重放/清空） | OPS-16..18 | — | complete | 死信查看/重放/清空 + 前端入口 / `user_task_closure_pass` / `check_user_task_closure.sh` |
| J3-S7 | 审计追溯 | OPS-15 | — | complete | 审计日志可查 + 前端入口 / `user_task_closure_pass` / `check_user_task_closure.sh` |
| J3-S8 | AI 诊断服务 | AI-01..05 | — | complete | 案例检索/诊断/报告/反馈/规则草稿全链路 / `user_task_closure_pass` / `check_user_task_closure.sh` |
| J3-S9 | AI 规则治理（草稿→审批/驳回） | RULE-01..06, OPS-06/19 | — | complete | AI 规则全生命周期 + 评测回归门 / `user_task_closure_pass` / `check_user_task_closure.sh` |
| J3-S10 | AI 持久化可观测与控制面 | OPS-07/08/09/20..24 | — | complete | AI 持久化状态/数据/实时流/历史 + drain / `user_task_closure_pass` / `check_user_task_closure.sh` |

---

## 6. 缺口与止损（唯一开环点）

| 缺口 | 所在阶段 | 影响 | 止损口径 |
|---|---|---|---|
| 计费定价/账单结算 + 自助开通前端视图未落地 | J2-S3（partial） | 租户管理员商业闭环未端到端走通 | `commercial-metering` 能力续建至 closed，阶段转 complete |
| 数据域（遥测时序）冻结 | J1-S7（frozen） | 终端用户「数据回流」段退出当前分母 | 保持冻结，复审触发见 `docs/adr/0007-data-plane-freeze.md` |

> 除上述 2 项外，全旅程 **18/19 非 frozen 阶段 `complete`**；数据域与商业计费为**唯一**未闭环面。

---

## 7. 门禁与复现（卡结果）

| 项 | 内容 |
|---|---|
| 门禁脚本 | `scripts/check_user_journey_closure.sh` |
| 口径 SSOT | `.trae/governance/gates.json → user_journey_closure` |
| 旅程 SSOT | `.trae/governance/user-journey-register.json` |
| CI 阻断层 | `.github/workflows/ci-cd.yml → user-journey-closure-guard` |
| 元门禁否证 | `bash scripts/check_gate_selftest.sh user_journey_closure`（注入故障 → rc=1 证明非空壳） |
| 6 维判据 | J0 SCHEMA / J1 TASK_REF / J2 CAP_REF / J3 ACCEPTANCE / J4 COVERAGE / J5 STAGE_STATE |
| 度量字段 | `journey_stage_completion_rate`（落 `.trae/status_snapshot.json`） |

**复现命令**：

```bash
bash scripts/check_user_journey_closure.sh
```

**变更影响（改这里必查那里）**：改用户旅程 → 同步 `.trae/governance/user-journey-register.json`；改用户任务 → 同步 `user-task-register.json`（`check_user_task_closure.sh` 判漂移）；改能力 → 同步 `capability-register.json`（`check_capability_closure.sh` 判漂移）。三者任一漂移 → `check_user_journey_closure.sh` rc=1。
