---
name: "aiot-github-ops"
description: "AIoT GitHub 连接器统一入口：把 GitHub 操作划归 mcp_GitHub（对话内只读/单次写）、gh CLI（终端/CI 批量幂等）、本 Skill（多步编排）三条通道，覆盖仓库/文件/分支/提交/Issue/PR/Review/Release/CI 触发全能力全景与缺口补位。当需要 GitHub 仓库协作、PR/Issue 闭环、CI 触发重跑、Release/Tag、或在 Trae 内提升驱动 GitHub 效率时触发。"
---

<!-- GATE-FIRST
  谓词: Skill 白名单登记数 = 1 且 mcp_GitHub 工具域覆盖 ≥ 4 且 check_trae_baseline.sh 退出码 = 0
  门禁脚本: scripts/check_trae_baseline.sh
  度量字段: gate_first_coverage
-->

# AIoT GitHub 连接器统一入口（GitHub Ops）

## 定位 / 绑定
- 本 Skill 不绑定项目 read-only Agent；为**编排执行类**（同 `aiot-remote-dev`、`vibe-ops-master`），执行体 = `mcp_GitHub`（对话内）+ `gh` CLI（终端/CI）双通道。
- 目标：把「GitHub 操作」从「每次现查文档、现写命令」压成「单入口路由 + SSOT 共享 + 缺口模板」。

## 触发条件
- 用户要求「PR / Issue / 分支 / Review 闭环」「CI 触发 / 重跑」「Release / Tag / 打标」「提升 Trae 驱动 GitHub 效率」「GitHub 连接器是否完整」。

## 事实源（权威依赖声明，先读）
- `scripts/lib/services.json` → `github` 段（仓库/owner/源码 URL **唯一事实源**）
- `scripts/lib/common.sh` → `github::repo()` / `github::owner()` / `github::repo_url()` / `github::image_source()` / `github::guard()`
- `.trae/checklists/MCP_BASELINE.md` → 「GitHub 协作边界」（mcp_GitHub vs gh CLI 分工正文）
- `~/.trae/mcps/<scene>/solo_agent/mcp_GitHub/tools/*.json` → 本机工具清单（当前 26 个）
- `.github/workflows/ci-cd.yml` → CI 门禁接线（PR 状态回灌源）

## GitHub 核心能力全景（26 工具 → 5 域）

| 域 | 能力 | mcp_GitHub 工具 | gh CLI 对应 | 通道结论 |
|---|---|---|---|---|
| 仓库/文件（5） | 搜仓 / 建仓 / 读文件 / 写文件 / 批量推文件 | `search_repositories` `create_repository` `get_file_contents` `create_or_update_file` `push_files` | `gh repo` `gh api` | 对话内单次 → MCP；批量 → CLI |
| 分支/提交（2） | 建分支 / 列提交 | `create_branch` `list_commits` | `git` `gh api` | 对话内 → MCP；批量 → CLI |
| Issue（6） | 建/列/读/改/评论/搜 Issue | `create_issue` `list_issues` `get_issue` `update_issue` `add_issue_comment` `search_issues` | `gh issue` | 单次 → MCP；批量播种 → CLI |
| PR/Review（10） | 建/列/读/改 PR，取文件/状态/评论/评审，提交评审，合并，更新分支 | `create_pull_request` `list_pull_requests` `get_pull_request` `get_pull_request_files` `get_pull_request_status` `get_pull_request_comments` `get_pull_request_reviews` `create_pull_request_review` `merge_pull_request` `update_pull_request_branch` | `gh pr` | 单次 → MCP；CI 批量 → CLI |
| 检索/协作（3） | 搜代码 / 搜用户 / Fork | `search_code` `search_users` `fork_repository` | `gh search` `gh repo fork` | 对话内 → MCP |

> 只读面：`search_*` `get_*` `list_*`（MCP 只读，零副作用）；写面：`create_*` `update_*` `merge_*` `push_files`（受 NotifyUser 审批约束）。

## 通道划分（MCP / Skill / gh CLI 三段式）

| 通道 | 定位 | 触发场景 | 边界 |
|---|---|---|---|
| `mcp_GitHub` | 对话内交互 | 单次查询 / 单次写（PR/Issue/分支/review） | 无法被 shell 调用；不承载批量/CI |
| 本 Skill（编排） | 多步工作流编排 | 「建分支→推文件→开 PR→等 CI→合并」等链条 | 只路由与编排，写操作先审批 |
| `gh` CLI | 终端/CI 批量幂等 | 批量播种 labels/milestones/issues、CI 触发/重跑、Release/Tag、删分支/文件 | 可入 `scripts/*.sh` 与 CI；重复执行无副作用 |

**铁律**：三者共享同一 SSOT（`services.json` github 段），**禁止各自硬编码仓库名**（`AIOT-java` 仅为本地目录名，非仓库名；仓库 = `aidencck/AIOT_Project`）。

## 缺口与补位（mcp_GitHub 未覆盖 → gh CLI 承接）

| 缺口 | 现状 | 补位命令（gh CLI） |
|---|---|---|
| G1 CI 触发/重跑 | MCP 仅 `get_pull_request_status` 只读 | `gh workflow run <wf> --ref <branch>` / `gh run rerun <id> --failed` |
| G2 Release/Tag | MCP 无 | `gh release create <tag> --generate-notes` / `git tag -a <tag> && git push origin <tag>` |
| G3 label/milestone | MCP 无 | `gh issue edit <n> --add-label <l>` / `gh label create` / `gh api repos/{owner}/{repo}/milestones -f title=<t>` |
| G4 删分支/文件 | MCP 无 | `gh api -X DELETE repos/{owner}/{repo}/git/refs/heads/<b>` / `gh api -X DELETE repos/{owner}/{repo}/contents/<path>` |

## 效率提升机制（Trae 驱动 GitHub）

1. **单入口收敛**：所有 GitHub 任务经本 Skill 路由，免每次现查命令与文档。
2. **SSOT 共享**：仓库/owner/URL 唯一来自 `services.json` github 段，`github::guard` 已在 CI `service-registry-guard` 校验漂移。
3. **幂等批量**：写面批量任务落 `gh` CLI，可入 CI 重复执行（MCP 仅为对话内单次）。
4. **缺口模板化**：G1–G4 预置命令模板，缺 MCP 能力时零查询成本补位。
5. **门禁回灌**：CI 状态经 `get_pull_request_status` / `gh run view --log-failed` 回灌 L5 门禁证据。

## 执行门禁（硬性，禁跳步）
1. 先读 SSOT：`scripts/lib/services.json` → `github` 段；写操作引用 `github::repo()`，不写裸仓库名。
2. 按「通道划分」表选通道：单次 → `mcp_GitHub`；多步 → 本 Skill 编排；批量/CI → `gh` CLI。
3. 写操作（PR/Issue/comment/merge/Review/Release/删分支文件）**先 `NotifyUser` 审批**，获确认后执行。
4. 每步输出 cite：工具名或命令 + 返回字段（如 PR 号 / run-id / status）。
5. CI 相关操作以 `gh run view <id> --json conclusion` 的 `conclusion` 字段为唯一判据。

## 输出模板
| 通道 | 能力 | 命令/工具 | 结果 | cite |
|---|---|---|---|---|
| mcp_GitHub / gh | <域-能力> | <工具名或 gh 命令> | <成功/失败 + 关键字段> | <文件:行 或 URL> |

## 验收口径
- 通过 = 每步命中 SSOT 仓库（`github::repo()` = `aidencck/AIOT_Project`）且无裸硬编码仓库名 且 写操作有 NotifyUser 审批记录 且 每步结果带 cite。
- 不通过 = 出现非 SSOT 仓库引用 / 写操作未审批 / 缺 cite / CI 判据非 `conclusion` 字段。

## 安全约束
- 密钥/token 不落仓库；`gh` 认证走本机凭据，不写配置文件。
- 默认只读（`search_*` / `get_*` / `list_*`）；写面先 `NotifyUser` 审批。
- 禁 `git push --force` 至 `main`；合并走 PR + CI 门禁。
