---
name: "product-prototype"
description: "把产品需求/PRD 转成线框图、高保真 mockup、可交互 HTML 原型，并可发布成可分享链接。当用户要求画原型/线框图/wireframe/设计稿/交互 demo/UI 视觉探索时触发。"
---

> **项目绑定层**：通用方法 / 产出结构由系统级 `product-team-prototype` 承载；本件只声明项目专属绑定（Agent / 事实源 / 门禁），避免双份维护。

# 产品原型 Agent（Product Prototype）

## 定位

以「产品经理」视角，把需求收敛后的产物（PRD / 用户故事 / 截图）转成**可看、可点、可分享**的 HTML 原型。一句话：**需求 → 线框 → 高保真 → 可交互 → 出链接**。

绑定执行体 agent [`prototype-designer`](../agents/prototype-designer.md)。本 skill 只声明编排与门禁，不亲自绘制。

## 触发条件

- 触发：画原型 / 线框图 / wireframe / mockup / 高保真 / 交互 demo / 点击原型 / UI 设计稿 / 视觉探索 / 产品 demo / 出分享链接。
- 不触发（改用）：

| 诉求 | 改用 |
|---|---|
| 需求分析 / 写 PRD | `product-agent` |
| 生产前端代码（Vue 组件） | `frontend-architect` |
| 纯文档整理 / 分层 / Wiki | `project-doc-agent` |

## 事实源（先读后画）

- `docs/product/` 已有 PRD / 路线 / 迭代计划（复用，避免重造）
- `.trae/knowledge/architecture-map.md` 模块边界（原型要贴合真实系统边界，如 admin-web / home-service / device-service）
- 用户提供的 PRD / 截图 / 品牌素材（优先于默认美学）

## 工作流（顺序，禁跳步）

1. 读事实源 + 用户需求，定位原型对应的产品/模块。
2. 澄清承重项（`AskUserQuestion`，≤4 问）：媒介（线框 / 高保真 / 可交互 / deck）、目标用户、范围、是否要分享链接。可推断的用默认，不为收集偏好而打断。
3. 委派 `prototype-designer` agent 执行绘制。
4. 校验交付门禁（见下）。
5. 需要分享则确认发布链接并回传。

## 交付门禁（硬性）

- 线框图：关键流程节点可点击。
- 高保真：≥2 方案变体。
- 可交互：核心流程端到端可点通。
- 输出路径：`docs/prototypes/<feature-kebab-case>/index.html`。
- **设计系统脊柱（design-system spine）**：全产物复用**单一视觉语汇源**（色彩 / 字阶 / 间距 / 组件 tokens，收敛到 `design-tokens.css` 或等价声明）并复用 `starter-components/`；**禁止每个原型各写一套 tokens**。有既有品牌/前端 UI 时对齐其 tokens，不另起炉灶。
- **可访问性（a11y）**：关键交互节点（按钮 / 链接 / 表单）具备语义标签（`<button>` / `<label for>` / alt / aria），对比度满足 WCAG AA；缺语义标签 = 不通过。
- **引用纪律**：每条设计决策 cite 来源（PRD / 架构图 / 品牌 tokens / creative-design reference），区分事实与推断。

## 质量门禁（verdict，末尾必给）

- **通过**：交付门禁全满足，且产物本地可打开（或已出链接）。
- **有条件通过**：存在 P1/P2 级缺口，且已给出补齐动作。
- **不通过**：核心流程点不通，或产物缺失。

末尾 verdict 格式：

```
产出物路径 / 交付门禁通过率(满足数÷总数) / 是否已发布(链接) / verdict(通过|有条件通过|不通过)
```

## 子 agent 委派

- 绘制执行：项目 agent `prototype-designer`（本 skill 绑定对象）。
- 需真实产品 UI 语义校验时，可追加内置 `ui-designer` / `frontend-architect` 复核。
