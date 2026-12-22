# AGENTS.md — AIOT Cloud 项目 AI 协作统一入口

```bash
./aiotctl doctor            # G0 环境自检：issue=0 才继续
./aiotctl build all         # G1 构建：jar + image 产出
./aiotctl test <suite>      # G2 测试：communication|e2e|webhook|mqtt|shadow
```

> 跨工具根规则入口（Trae / Codex / Cursor / OpenCode 共读）。红线正文见 `.cursorrules`（唯一执行口径）；治理体系见 `.trae/`。
> 硬门禁：本文件 ≤ 200 行 + 首 10 行含上述 3 条命令 + 含 `.cursorrules` 指针且红线 5 域一致（由 `scripts/check_vibe_gates.sh` 校验，阈值 SSOT = `.trae/governance/gates.json`）。

## 1. 项目事实（30 秒）

- 形态：Maven 多模块微服务（8 服务），网关 8080 起；端口 SSOT = `scripts/lib/services.json`。
- 主链路：Edge-Agent → Rule-Engine → Cloud AI(Ollama) → Feedback → 案例库。
- 中间件：MySQL / Redis Streams / EMQX / Nacos。
- 量产面：Gateway + Auth + Device + Home；Rule/Shadow/MQTT-Adapter/Data-Parser 为可运行待产品化。

## 2. 规则优先级（冲突时按序）

`安全红线(P0/P1) > 架构分层 > 接口契约 > 性能与可观测 > 代码风格`

- 唯一执行口径：`.cursorrules`
- 深度规范：`docs/development_standards.md`、`docs/AI_DEVELOPMENT_VERIFICATION.md`

## 3. 开发流程（RDV：需求验证驱动）

1. 先确认 AC（`docs/sprints/*`）；无 AC 先补模板。
2. 先测后码：先写 JUnit5 + Mockito 骨架（成功/失败/边界/越权/并发），允许初始失败。
3. 实现至测试全绿；核心方法注释标 `// Implements [AC-ID]`。
4. DoD：单测全绿 + AC 清单勾选完成。

## 4. 必守红线（指针，正文见 `.cursorrules`）

- **安全**：DELETE/UPDATE 涉 `resourceId + homeId(tenantId)` 必二次校验归属；`/api/**` 默认鉴权；密钥只来自环境变量。
- **数据**：DDL/索引/约束**只走** `aiot-db-migrator` 的 Flyway；禁止直改生产库。
- **AI**：诊断结果**必过** `AiSchemaValidator` 归一化。
- **通信**：跨服务内部接口 `/api/v1/internal/**` + `X-Internal-Token`；关键链路用 Redis Stream + ACK，禁 Pub/Sub。
- **发布**：单服务灰度 + 自动回滚；禁 `docker compose up -d` 全量覆盖生产。

## 5. 治理资产地图（`.trae/`）

| 资产 | 路径 | 用途 |
|---|---|---|
| 编排脑 | `.trae/agents/vibe-ops-master.md` | L0 感知 → L4 沉淀 |
| read-only 分析 Agent | `.trae/agents/*.md` | 安全/一致性/schema/边界/测试/规格 |
| 项目 Skill | `.trae/skills/*/SKILL.md` | 运维/审计/校验/产品/文档 |
| SSOT 知识库 | `.trae/knowledge/{architecture-map,known-risks}.md` | 架构地图 / 风险库 |
| 门禁清单 | `.trae/checklists/*.md` | 性能/发布回滚/Skill 范围/MCP |
| 门禁 SSOT | `.trae/governance/gates.json` | 阈值/词表/扫描范围/边界 glob 唯一来源 |
| 状态快照 | `.trae/status_snapshot.json` | L0 感知输入（须 ≤ 24h 新鲜） |

## 6. 可观测与门禁

- Gate：G0 自检 → G1 构建 → G2 测试 → G3 迁移 → G4 发布门禁 → G5 灰度 → G6 验证 → G7 观测。
- 成功唯一判据：`./aiotctl verify <env>`（TCP+健康）+ `scripts/perf/assert_perf_gate.py` JSON `status=passed`。

## 7. 并行与隔离

- 多任务并行时**每个任务用独立 `git worktree` checkout**，禁止共享工作区，防编辑互相覆盖。

## 8. 变更影响清单（改这里必查那里）

| 改这里 | 必查这里 |
|---|---|
| 服务职责 | `.trae/knowledge/architecture-map.md` + README 状态列 + `scripts/lib/services.json` |
| 路由 | Gateway `application.yml` + 前端 `api/*.ts` + 契约测试 |
| DB 表 | `aiot-db-migrator` Flyway + 实体/Repository + 契约 |
| 事件/DTO | `edge/contracts/*.schema.json` + 全部消费者 + 契约套件 |
| 端口 | `scripts/lib/services.json`（AIOT-GEN 生成，禁手改） |

## 9. 治理门禁自检

```bash
bash scripts/check_trae_baseline.sh               # .trae 四子系统完整性
bash scripts/check_vibe_gates.sh                  # 根规则/快照/模糊门禁（阈值 SSOT=governance/gates.json）
bash scripts/check_vibe_gates.sh --require-fresh   # 编排 L0 入口：断言快照 age ≤ 24h
bash scripts/check_spec_review_gate.sh            # 边界类变更必须有 AC 对齐报告
bash scripts/check_gate_first.sh                   # 治理类变更必须带「谓词+门禁脚本+度量字段」三件套
bash scripts/check_adr_gate.sh                     # 边界类变更必须留 ADR（docs/adr/）
bash scripts/check_code_doc_drift.sh               # 代码↔文档漂移=0（端口/服务表/成熟度/服务职责）
bash scripts/check_risk_register.sh               # 风险库状态列受控词表 + struct_debt 与快照一致
bash scripts/check_gate_selftest.sh               # 元门禁：runnable 维度否证实跑（防空壳门禁刷分）
bash scripts/check_agent_spec.sh                  # Agent 定义规格（frontmatter/tools/注册表）合规率=100%
```

## 10. 安全约束

- 密钥/密码不落仓库；默认值缺失即 fail-fast。
- 写操作（deploy / rollback / migrate / 改知识库状态列）先 `NotifyUser` 审批。
