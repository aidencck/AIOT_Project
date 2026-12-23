# AIoT 智能家庭网关 · 营销物料交付包（creative-team + market-team）

> 生成器族：creative-team（index / image / video / app-asset）· market-team（strategy / content），均 L3 系统级
> 主体：AIoT 智能家庭网关（AIoT Smart Home Hub）｜品牌：AIOT Cloud｜语言：中英双语
> 渠道：电商（Amazon/淘宝）· 短视频社媒（抖音/Reels/Shorts）· 应用商店（App Store/Google Play）· B2B 官网
> 事实 SSOT：[anchoring-card.md](../00-anchor/anchoring-card.md)（卖点/数值回指其 §3 已核实事实）
> 市场口径 SSOT：[product-marketing.md](../../.agents/product-marketing.md)（ICP/定位/信息房/声线/竞品，唯一信源）

## 1. 产物清单

| 阶段 | 目录 | 产物 | 数量 |
|---|---|---|---|
| 事实锚定 | `00-anchor/` | `anchoring-card.md`（事实分层 `[已核实]/[行业公开]/[待核实]`） | 1 |
| 市场定位 | `../../.agents/` | `product-marketing.md`（五章节：ICP/Positioning/Messaging/Voice/Competitors，中英双语） | 1 |
| 商品图片 | `10-images/` | hero / white_bg / detail / lifestyle / social_crop / feature_callout×2（每图附 sidecar 六键） | 7 |
| 商品视频 | `20-video/` | `short-ad-9x16-v1.mp4`（真实渲染 1080×1920 / 15s / 30fps / h264+aac，附 sidecar）+ `storyboard.md`（四段 + 钩子变体×3）+ 关键帧 `hook-frames/hook-01..03` | 1 + 1 + 3 |
| App 商店素材 | `30-app-assets/` | app-icon（1024²）/ feature-graphic（1024×500）/ iOS 截图×3（1206×2622）/ Android 截图×3（1080×1920）（附 sidecar） | 8 |
| 营销文案 | `40-content/` | 电商 listing / 商店元数据 / 社媒贴文 / B2B 落地页 / 发布长文（六键 frontmatter，中英双语） | 5 |
| 真实界面截图 | `50-ui-shots/` | aiot-admin-web 真实 Vue 渲染：dashboard / devices / homes / alarms / login（1440×900 @2x） | 5 |
| 交付证据 | `90-deliver/` | 各阶段门禁 verdict JSON、族级聚合、trace/dataset、确定性生成器 | — |

图片资源合计 **18 张**（7 + 3 + 8），真实界面截图 **5 张**，营销文案 **5 篇**，视频成品 **1 个**，全部通过对应门禁。

## 2. 门禁证据（机读 · `90-deliver/verdicts/`）

| 门禁 | 谓词 | value / threshold | 判定 | 证据 |
|---|---|---|---|---|
| `image_gate` | `image_asset_pass_ratio` | 1.0 / 1.0 | **PASS** | 7/7 合格；dim_ok 7；white_rule_ok 7；placeholder 0 |
| `video_gate` | `video_asset_pass_ratio` | 1.0 / 1.0 | **PASS** | 四段齐（sections_ok=4）；hook_variants=3；15s≤15s；9:16；placeholder 0 |
| `app_asset_gate` | `app_asset_pass_ratio` | 1.0 / 1.0 | **PASS** | 8/8 合格；iOS 3 / Android 3（∈[2,8]）；alpha_free 8；首图文案齐 |
| `strategy_gate` | `strategy_ssot_completeness` | 1.0 / 1.0 | **PASS** | 五章节 5/5 齐全；竞品 9；voice_ok；placeholder 0 |
| `content_gate` | `content_delivery_pass_ratio` | 1.0 / 1.0 | **PASS** | 5/5 合格；六键齐 5；占位符 0；禁用词命中 0 |
| `family_gate` | `family_asset_completion_ratio` | 1.0 / 1.0 | **PASS** | 3 子件全绿 |
| `trace_emit` | `stage_pass_ratio` | 1.0 | **PASS** | traces 3 / pass 3 / routed_to_dataset 0 |

- 复现命令见 §5；证据文件：`verdicts/{image,video,app_asset,strategy,content}_gate.json`、`family_gate.json`、`trace_emit.json`、`traces/creative-team.jsonl`、`eval/creative-team_cases.jsonl`。

## 3. 成品层新增（本轮补齐）

- **真实视频 mp4**：`20-video/short-ad-9x16-v1.mp4` —— PIL+numpy 逐帧渲染 → stdin 直灌 ffmpeg `rawvideo` 合成，非分镜。ffprobe 实测：`h264 / 1080×1920 / yuv420p / 30fps / 450 帧 / 15.000000s` + `aac 48kHz 立体声`，874,920 bytes。生成器可复现：`python3 90-deliver/gen_short_ad.py`。
- **真实前端界面截图**：`50-ui-shots/*.png` —— 启动真实 `aiot-admin-web`（Vue3+Vite）dev server，用 Playwright 走真实组件渲染 + 路由级 API 契约桩（`ctx.route` 按 `src/types/*` 契约回灌），非合成设备框。落地方案与排障见 `90-deliver/shoot_admin_web.cjs`。
- **中英双语文案**：`40-content/*.md` —— 一源（市场 SSOT + 锚定卡）多形态（电商/商店/社媒/落地页/长文），六键 frontmatter + 声线禁用词机械预检全绿。

## 4. 合规红线落地

- **主图纯白底无叠加**：`hero` / `white_bg` 角点像素 254–255（实测），sidecar 声明 `background:"white"` + `has_overlay:false`。
- **商店素材无 alpha**：8 件全部 `hasAlpha: no`（实测）。
- **精确像素**：app-icon 1024×1024、feature-graphic 1024×500、iOS 1206×2622、Android 1080×1920；视频 1080×1920；界面截图 1440×900 @2x（均实测一致）。
- **无第三方标识 / 无水印**：商店素材与视频为确定性合成（品牌色 `#0f172a` / `#38bdf8` / `#22c55e`），界面截图为自研后台真实渲染，均不含第三方 logo 与 AI 水印；视频 sidecar `has_watermark:false`。
- **宣称合规**：文案不使用绝对化/无证据夸大表述（`content_gate` 禁用词命中 0）；数值宣称（`1,000` 台 / 影子收敛率 `1.0000` / `p95=342.847ms` / 一次性解决率 `0.98`）逐条回指锚定卡 §3 与市场 SSOT Evidence 列。

## 5. 缺口闭合度（本轮）

| 层 | 上轮状态 | 本轮状态 | 判定 |
|---|---|---|---|
| 市场定位 SSOT | 无 | `.agents/product-marketing.md`（strategy_gate PASS） | **已闭合** |
| 营销文案（文本层） | 无 | `40-content/` 5 篇中英双语（content_gate PASS） | **已闭合** |
| 视频成品 | 仅分镜 storyboard | 真实 `short-ad-9x16-v1.mp4`（ffprobe 机检） | **已闭合** |
| 真实界面截图（桌面运维台） | 仅合成设备框 mock | `50-ui-shots/` 5 张真实 Vue 渲染 | **已闭合** |
| 移动端 App 商店真机截图 | 合成 mock | 仍为合成 mock | **仍缺口**（仓库仅有 `aiot-admin-web` 桌面控制台，无消费者移动端 Web 前端） |
| 文生视频端点 | 缺失 | 降级为确定性合成（ffmpeg） | **降级闭合**（`degraded`，非文生视频） |

## 6. 待核实项 `[待核实]`（须客户 / 设计回填）

| 项 | 当前值 | 说明 |
|---|---|---|
| 正式 SKU | `AIOT-HUB-001` | 设定值，待商品系统确认 |
| 硬件规格（协议/接口/尺寸/重量/供电/价格） | 见锚定卡 §4 | 创意假设，未伪装为事实 |
| 移动端 App 商店真机截图 | `30-app-assets/` 合成设备框 | 仓库无消费者移动端前端；上线前须以真机 / 真 UI 替换 |
| 文生视频 | 确定性合成 mp4 | 未接入文生视频端点，当前为 ffmpeg 合成（可控、可复现、无水印） |

## 7. 复现

```bash
S=~/.trae/skills
# —— 图片 / 视频 / 商店素材门禁 ——
bash $S/creative-team-image/scripts/image_gate.sh         marketing/10-images
bash $S/creative-team-video/scripts/video_gate.sh         marketing/20-video
bash $S/creative-team-app-asset/scripts/app_asset_gate.sh marketing/30-app-assets
# —— 文本层门禁（市场 SSOT + 文案）——
bash $S/market-team-strategy/scripts/strategy_gate.sh .agents/product-marketing.md
bash $S/market-team-content/scripts/content_gate.sh   marketing/40-content .agents/product-marketing.md
# —— 族级聚合 / trace ——
bash $S/creative-team-index/scripts/family_gate.sh    marketing/90-deliver/verdicts
bash $S/creative-team-index/scripts/trace_emit.sh     marketing/90-deliver/verdicts \
     marketing/90-deliver/traces marketing/90-deliver/eval end-to-end
```

- **成品视频**（确定性合成，可复现）：`python3 90-deliver/gen_short_ad.py`（PIL + numpy + ffmpeg；字体 Arial Unicode）。
- **真实界面截图**（需 dev server 在跑）：

  ```bash
  (cd aiot-admin-web && npm run dev) &        # Vite dev server :5173
  NODE_PATH="$(npm root -g)/.." node marketing/90-deliver/shoot_admin_web.cjs
  ```

  说明：脚本用 `chromium.launch({channel:'chrome'})` 走系统 Chrome，并对**同源 `/api/...`** 做契约桩（谓词按 `URL.pathname` 判定，避免误伤 Vite 源模块 `/src/api/*.ts`）。

## 8. 人工评审项 `[H]`（门禁不伪判）

- 商品图：构图美学 / 品牌一致性 / 场景真实感。
- 短视频：钩子质量 / 剪辑节奏 / 画面真实感。
- 商店素材：首图文案吸引力 / 设备框美学 / ASO 转化预判。
- 文案：定位/信息房/声线**质量**（门禁仅判结构 + 禁用词；改写质量与声线一致性为人工评分）。
