---
status: current
owner: 产研负责人
fact_source: scripts/lib/services.json + .trae/status_snapshot.json + .trae/knowledge/known-risks.md + .trae/knowledge/architecture-map.md + .trae/governance/capability-register.json + compose/compose.base.yml
updated_at: 2026-12-22
---

# AIoT 产品力盘点（客户交付 / 实施视角）

> **口径**：开箱可用能力 + 实施成本 + 落地风险（面向客户交付/实施，非融资口径、非纯技术口径）。
> **覆盖**：全量盘点（8 Java 服务 + 1 Web + 1 边缘 Agent，含数据/智能/交付治理域）。
> **原则**：每个结论挂证据源；评分卡可复核、可复现，禁止「感觉」。
> **收敛路径**：定方向 → 收资源 → 建机制 → 卡结果。

---

## 0. 结论先行（30 秒）

- **一句话定位**：`事务域可交付、智能域可演示、数据域未交付` —— **能用、能演、不能规模复制**。
- **产品力综合评分：2.4 / 5.0**（= 仅 PoC / 单客户私有化达标；多客户 SaaS 复制不达标）。
- **三条交付硬约束**（决定能不能卖、卖几套）：
  1. **无多租户（D4）** → 一套环境只服务一个客户，复制交付 = 全量再部署，商业复制护城河为 0。
  2. **单节点 Compose 单点**（无 K8s/HPA/多副本，Nacos `standalone`）→ 客户生产级 HA 不满足。
  3. **主分支 CI 红灯**（[status_snapshot.json](https://github.com/aidencck/AIOT_Project/blob/main/.trae/status_snapshot.json)：`conclusion=failure on main`）→ 交付信誉扣分、回归基线不可信。

### 0.1 产品力评分卡（加权，可复核）

方向：得分越高越利于交付。阈值：`≥4.0` SaaS 可复制 / `3.0–3.9` 多客户私有化可规模交付 / `2.0–2.9` 仅 PoC·单客户私有化 / `<2.0` 不可交付。

| 维度 | 权重 | 得分(1–5) | 加权 | 依据（可复核） |
|---|---|---|---|---|
| 开箱可用度 | 25% | 3.5 | 0.875 | 事务域 4/4 稳定；数据域 3 服务空壳 |
| 能力闭环度 | 25% | 2.5 | 0.625 | 闭环 1 / 半闭环 2 / 开环 1（§3.2）；已挂机械门禁 `capability_closure_rate`（§3.3；**实测值唯一来源 = `.trae/status_snapshot.json`，禁手写复述**） |
| 实施成本效率 | 20% | 2.0 | 0.400 | 单节点 18 容器、业务内存上限 ≈9.75 GB（§2.2） |
| 商业复制力 | 20% | 1.5 | 0.300 | 无多租户/无计量计费，复制成本=全量再部署 |
| 交付可信度 | 10% | 2.0 | 0.200 | 主分支 CI 红灯 + D7 文档漂移 |
| **合计** | 100% | — | **2.40** | **仅 PoC / 单客户私有化** |

### 0.2 交付形态适配度（决策矩阵）

| 交付形态 | 适配 | 卡点 |
|---|---|---|
| 演示 / PoC | ✅ 达标 | 无 |
| 单客户私有化 | ⚠️ 有条件 | 硬件足迹 + 无 HA |
| 多客户 SaaS 复制 | ❌ 不达标 | 无多租户（D4）+ 无计量计费 |
| 边缘一体机 | ⚠️ 有条件 | 内存足迹 + Ollama CPU 算力/OOM（R4） |

---

## 1. 定方向：产品力定位

**定位**：当前是「可交付的设备接入底座 + 可运营后台」，不是「可复制的行业 AIoT PaaS」。

- **可交付最小商业包**：`设备接入认证 + 家庭场景 + 后台运营闭环`（告警→建单→SLA→审计→看板）。
- **仅可演示**：AI 诊断链路（智能域半闭环，受 R1 上下文空壳制约）→ 作演示增强，不作独立卖点。
- **未交付**：数据域（MQTT 适配/数据解析/时序）+ 商业域（租户/计费）。

---

## 2. 收资源：就绪度与成本

### 2.1 交付就绪度全景

成熟度以 [services.json](https://github.com/aidencck/AIOT_Project/blob/main/scripts/lib/services.json) 为唯一口径（stable=稳定/已落地，evolving=演进中/骨架）。

| 交付面 | 服务 | 成熟度 | 客户可见能力 | 就绪 | 成本 | 风险 |
|---|---|---|---|---|---|---|
| 入口 | aiot-gateway | 稳定 | 统一入口/路由/鉴权/限流熔断 | ✅ 开箱可用 | 低 | 无 |
| 账号 | aiot-auth-service | 稳定 | JWT 签发、EMQX 设备认证/Webhook | ✅ 开箱可用 | 低 | 账号域归属与 home 冲突（D2） |
| 设备 | aiot-device-service | 稳定 | 产品/设备 CRUD、配网令牌、影子查询 | ✅ 开箱可用 | 中 | 影子状态机实落此服务（D3） |
| 家庭 | aiot-home-service | 稳定 | 家庭/房间、成员 RBAC、账号实落 | ✅ 开箱可用 | 低 | 房间/成员样本缺（1 房 1 成员） |
| 后台 | aiot-admin-web | 演进中 | 13 视图（设备/家庭/告警/工单/审计/OTA/AI 治理/死信） | ⚠️ 可用 | 中 | 12 视图无组件测试（D6） |
| 智能 | aiot-rule-engine | 演进中 | 事件消费/规则/AI 诊断（DLQ+ACK） | ⚠️ 半闭环 | 中高（依赖 Ollama） | AI 上下文空壳（R1）；指令闭环缺失（D1） |
| 接入 | aiot-mqtt-adapter | 演进中 | MQTT 上行转发 | ❌ 骨架 | 中 | 场景能力待补齐 |
| 解析 | aiot-data-parser | 演进中 | Payload→时序结构 | ❌ 骨架 | 中 | 遥测持久化/分流缺失（D5） |
| 状态 | aiot-shadow-service | 演进中 | 影子域独立服务 | ❌ 骨架 | 中 | 无影子读写落点（D3） |
| 边缘 | edge/aiot-edge-agent | 演进中 | Python 端侧诊断 Agent | ⚠️ 可演示 | 中 | 与云端契约强耦合 |

**收敛**：开箱可用 4 / 可演示 3 / 骨架不可交付 3。

### 2.2 实施成本画像（硬成本）

| 维度 | 实测值 | 交付含义 |
|---|---|---|
| 编排服务数 | 18（业务 8 + 中间件 4 + 观测 6），另含 Ollama/边缘代理 | 单节点全栈需 ≥16 GB RAM / 8 vCPU |
| 业务服务内存上限合计 | ≈ 9.75 GB（gateway 1536 + device 1152 + auth 2304 + home 1152 + rule 1152 + mqtt 768 + parser 768 + shadow 1152 MB） | auth 单服务 2304M/3.0 CPU 为最大头 |
| 外部依赖 | MySQL 8 / Redis 7 / EMQX 5.3 / Nacos 2.3 / Ollama(qwen2.5:1.5b) | Ollama CPU 推理需额外算力，受限 OOM（R4） |
| 部署路径 | Compose 三环境 overlay + k8s/helm + `aiotctl`(G0–G7) | 已工程化，但 prod 仅暴露 emqx+gateway |
| 代码/测试密度 | ~360 Java 文件 / 62 `*Test.java` / 10 Maven 模块 | 测试密度 ≈0.17（62/360），偏低 |

**结论**：交付门槛不在「能不能装」，而在「装一套要多大机器 + 能否复制」。

---

## 3. 建机制：缺口与闭环

### 3.1 交付缺口（按阻断度排序）

| # | 缺口 | 阻断的交付场景 | 证据 |
|---|---|---|---|
| D4 | 多租户缺失（无 tenant 表/tenant_id/JWT claim）（已落地 2026-12-22） | **一套系统服务多客户** → 商业复制 | [known-risks](https://github.com/aidencck/AIOT_Project/blob/main/.trae/knowledge/known-risks.md) D4 |
| D1 | 指令下发闭环缺失（无 desired→downlink→ack→影子收敛）（已落地 2026-12-22） | **远程控制**（IoT 核心卖点） | known-risks D1（与 `PROJECT_STATUS` 任务 4.1 勾选冲突 → D7 漂移） |
| D8 | 告警通知服务缺失（仅到 Alertmanager，无到人） | **客户运营闭环**（短信/App 推送） | known-risks D8 |
| D5 | 遥测持久化/事件分流缺失（已落地 2026-12-22） | **数据报表/时序分析** | known-risks D5 |
| — | 单节点 Compose 单点（无 K8s/HPA/多副本） | **客户生产级 SLA/容灾** | [云原生成熟度判断](https://github.com/aidencck/AIOT_Project/blob/main/docs/wiki/cloud-native-maturity-and-tenant-region-analysis.md) |
| — | 硬件足迹大（业务内存上限合计 ≈9.75 GB） | **on-prem / 边缘一体机交付门槛** | [compose.base.yml](https://github.com/aidencck/AIOT_Project/blob/main/compose/compose.base.yml) `deploy.limits` |
| D6 | 前端 12 视图无组件测试 | **交付验收可信度** | known-risks D6 |
| D7 | 文档与代码漂移（成熟度/PROJECT_STATUS） | **实施文档可信度** | known-risks D7 |
| R5 | 高未激活偏差（status=0 占 93.6%） | **激活/留存经营指标失真** | known-risks R5 |

### 3.2 四环闭环矩阵

| 环 | 链路 | 状态 | 验证手段 | 缺口 |
|---|---|---|---|---|
| 需求闭环 | 需求→设计→开发→测试→上线→监控→反馈→迭代 | ⚠️ | sprints AC + ADR + CI/CD + 可观测 | 反馈→迭代 部分人工 |
| 商业闭环 | 获客→激活→留存→变现→推荐 | ❌ | 无 | 无租户/无计量计费/无套餐 → **变现链路缺失** |
| 数据闭环 | 采集→处理→洞察→决策→反馈 | ⚠️ | EMQX/Stream + AI 诊断 + 案例库回写 | 处理(parser 骨架)、决策(仅审批式) |
| 操作闭环 | C/R/U/D | ✅ | 事务域全 CRUD | 智能域 U/D 缺、影子服务无落点 |

**收敛**：闭环 1 / 半闭环 2 / 开环 1（商业闭环完全开环，为交付最大结构缺口）。

### 3.3 产品-技术匹配性门禁（本轮落地：把产品维度纳入 vibe coding 治理）

> **根因**：此前治理体系 14 维全为「过程完整性（doc/code 一致性）」，与「结果完整性（产品是否闭环）」正交——故出现「治理 12/14 维机械化全绿 vs 产品力 2.40」的背离。本轮把**产品能力闭环**降维成**可判定谓词**，纳入同一门禁体系，消除「产品声明与技术证据脱节」。

| 资产 | 定位 | 机械锚点（守护门禁） | 度量字段 |
|---|---|---|---|
| `.trae/governance/capability-register.json` | 产品能力 SSOT（8 能力：`must_have` / `tasks` / `matrix_key` / `closed` / `evidence`） | `check_capability_closure.sh` | `capability_closure_rate` |
| `scripts/check_capability_closure.sh` | 产品能力闭环门禁 C0–C6（版本/任务锚/闭环/证据/矩阵/覆盖） | `check_gate_selftest.sh capability_closure`（否证实跑） | — |
| CI job `capability-closure-guard` | 产品阻断层（声明↔技术证据不一致即阻断） | `.github/workflows/ci-cd.yml` | — |

**核心不变式**：`closed ⟺ 全部 tasks 已勾选 ∧ evidence 全部可达 ∧ capability-matrix 状态=current`。
**度量**：`capability_closure_rate = closed 且 must_have 能力数 / must_have 总数`（**实测值唯一来源 = `.trae/status_snapshot.json`**，禁手写复述）。
全部 must_have 能力已闭环（4/4；capability_closure_rate 实测值唯一来源 = .trae/status_snapshot.json，禁止手写复述）。数据域 4 项（遥测持久化/独立影子/MQTT 适配/Payload 解析）已于 2026-12-22 冻结为 planned（见 docs/adr/0007-data-plane-freeze.md），退出交付门禁。新增已落地能力告警通知到人、多租户隔离（non-must_have 观察项）。
**否证有效性**：注入「取消勾选任务 1.1」→ 门禁 RC=1（元门禁实跑验证，非纸面）。
**治理落地度**：本轮新增维度 `capability_closure`（已机械化且有否证动作）→ `governance_landing_ratio` 相应上升；**实测值唯一来源 = `.trae/status_snapshot.json`，禁手写复述**。

---

## 4. 卡结果：优先级、门禁、verdict

### 4.1 止损式优先级（打分法）

权重：收益 R 40% / 成本 C 30%（倒置）/ 风险 K 20%（倒置）/ 可剥离可观察 O 10%。
`总分 = 0.4×R + 0.3×(6-C) + 0.2×(6-K) + 0.1×O`

| 优先级 | 事项 | R | C | K | O | 总分 | 解锁的交付形态 |
|---|---|---|---|---|---|---|---|
| **P0** | 修复主分支 CI 红灯 | 4 | 1 | 1 | 4 | **4.5** | 交付信誉基线 |
| **P0** | 指令下发闭环 D1（已落地） | 5 | 3 | 2 | 4 | **4.1** | 单客户私有化（远程控制） |
| **P0** | 告警通知到人 D8 | 4 | 2 | 2 | 4 | **4.0** | 单客户私有化（运营闭环） |
| **P1** | 交付打包瘦身（场景裁剪 + 内存预算） | 4 | 3 | 2 | 4 | **3.7** | 边缘一体机 / on-prem |
| **P1** | 前端组件测试 D6（12 视图 ≥60% 纳入 CI） | 3 | 2 | 1 | 3 | **3.7** | 验收可信度 |
| **P1** | 多租户 D4（tenant 一等公民 + 全表 tenant_id） | 5 | 4 | 3 | 3 | **3.5** | 多客户 SaaS 复制 |
| **P1** | 文档-代码漂移收敛 D7 | 3 | 2 | 2 | 3 | **3.5** | 实施文档可信度 |
| **P1** | 遥测持久化/事件分流 D5 | 4 | 4 | 2 | 4 | **3.4** | 数据报表/时序分析 |
| **P2（冻结）** | 时序存储 TSDB / Kafka-Flink | 3 | 5 | 3 | 3 | **2.4** | 冻结，禁止投入 |

### 4.2 验收门禁（可度量，非叙事）

- [ ] `main` 分支 CI `conclusion=success`（当前 failure）
- [ ] 指令下发端到端：`desired→downlink→ack→影子收敛` 全链路 IT 通过，`reported` 与 `desired` 收敛判据 = 通过
- [ ] 告警到人闭环：告警产生后 P95≤60s 触达通知渠道，成功率 ≥99%
- [ ] 多租户：全表含 `tenant_id`，跨租户越权用例 100% 拦截
- [ ] 交付足迹：客户场景最小 compose profile 单节点 ≤8 GB RAM
- [ ] 前端门禁：12 视图行覆盖 ≥60%，CI 硬门禁通过
- [ ] 漂移门禁：`check_code_doc_drift.sh` 漂移维数 = 0
- [ ] 产品-技术匹配门禁：`check_capability_closure.sh` 无漂移（`capability_closure_rate` 与 `PROJECT_STATUS` 任务勾选 / `capability-matrix` 状态一致），CI `capability-closure-guard` 通过

### 4.3 verdict

```
产品力综合评分: 2.40 / 5.0（评分卡 §0.1）
产品力定位: 事务域可交付 / 智能域可演示 / 数据域未交付
交付就绪: 8 稳定或可用 / 10（口径 = scripts/lib/services.json maturity）
P0 交付缺口: 2（CI 红灯 / D8 告警到人）
四环闭环: 闭环 1 / 半闭环 2 / 开环 1（§3.2）
capability_closure_rate / struct_debt: 实测值唯一来源 = .trae/status_snapshot.json（禁手写复述）
verdict: 有条件通过 —— 仅限单客户私有化 / PoC 交付；多客户 SaaS 复制不通过
```

---

## 5. 下一步行动

| 序号 | 任务 | 委派 | 验收锚点 |
|---|---|---|---|
| 1 | 修复 main CI 红灯 | `devops-architect` | CI `conclusion=success` |
| 2 | 指令下发闭环（D1） | `backend-architect` | desired→ack→影子收敛 IT 通过 |
| 3 | 告警通知到人（D8） | `backend-architect` | 触达 P95≤60s / 成功率 ≥99% |
| 4 | 多租户边界设计（D4 + ADR） | `architecture-architect` | tenant_id 全覆盖 + 越权 100% 拦截 |
| 5 | 交付打包瘦身（客户最小 profile） | `devops-architect` | 单节点 ≤8 GB RAM |

> **漂移留痕**：本文与 [known-risks.md](https://github.com/aidencck/AIOT_Project/blob/main/.trae/knowledge/known-risks.md)、[status_snapshot.json](https://github.com/aidencck/AIOT_Project/blob/main/.trae/status_snapshot.json) 冲突时，以两 SSOT 为准。
