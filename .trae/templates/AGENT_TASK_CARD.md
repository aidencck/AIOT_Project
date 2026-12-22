# AGENT TASK CARD

## 1. 基本信息

- 任务名称：
- 发起人：
- 日期：
- 优先级：`P0 | P1 | P2`

## 2. 任务定义

- 目标（1 句话）：
- 范围（服务/模块/目录）：
- 产品能力映射（capability id + 任务号，取自 `.trae/governance/capability-register.json`；非产品任务填 `N/A`）：
- 禁区（禁止改动范围）：
- 完成定义（DoD）：

## 3. 调度计划

- Skill（先选 1 个，按任务类型）：
  - 只读分析类：`aiot-security-audit` / `aiot-consistency` / `aiot-schema-validator` / `aiot-system-boundary` / `aiot-test-coverage`
  - 运维执行类：`aiot-remote-dev`
  - 编排/产品/文档类：`product-agent` / `project-doc-agent`
- 分析段并行计划（read-only Agent，按需勾选维度）：
  | 维度 | Agent | 勾选 |
  |---|---|---|
  | 安全 | security-auditor | ☐ |
  | 一致性/幂等 | consistency-analyzer | ☐ |
  | 测试覆盖 | test-coverage-analyzer | ☐ |
  | 架构边界 | system-boundary-analyzer | ☐ |
  | Schema | schema-validator | ☐ |
- 执行段（1 个，按改动类型）：
  - 通用修复：`general_purpose_task`
  - 后端：`backend-architect`
  - 前端：`frontend-architect`
  - 性能：`performance-expert`

## 4. 回传格式（强制）

- 结论：
- 证据（文件/脚本/测试）：
- 改动建议：
- 阻塞项：

## 5. 验收与留痕

- 验收结果：`通过 | 有条件通过 | 不通过`
- 验收证据链接：
- 风险残留：
- 下一步动作（owner + ddl）：

## 6. 复盘

- 本次有效做法：
- 本次失败做法：
- 可复用模板沉淀位置：
