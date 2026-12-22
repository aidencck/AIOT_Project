#!/usr/bin/env python3
"""
AIoT 拓扑生成器：从 scripts/lib/services.json（SSOT）派生/校验各端业务服务副本。

职责边界：
  - 业务服务端口（8 个 Java 服务）：由本生成器派生到 compose / k8s / 文档，禁止人手二次硬编码。
  - 文档托管面（真理层收敛 / W8）：architecture-map §1 服务表（服务/端口/职责/成熟度）与 README
    『项目状态』分组，同样由本生成器从 services.json（+ gates.json 成熟度词表/已登记偏差）重写
    AIOT-GEN 标记区，禁止手改。
  - infra 端口（mysql/redis/emqx/nacos/ollama）：由 scripts/lib/common.sh 的 service::guard 校验，
    aiotctl 运行时通过 infra::port 读取，不在此生成。

用法：
  python3 scripts/gen_topology.py            # 修正所有副本（写入）
  python3 scripts/gen_topology.py --check    # 仅校验，漂移则退出码 1（CI 门禁）
"""
import argparse
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SSOT_PATH = os.path.join(ROOT, "scripts", "lib", "services.json")
GATES_PATH = os.path.join(ROOT, ".trae", "governance", "gates.json")

# k8s services.<key> 命名（去 aiot- 前缀 + 驼峰）
K8S_KEYS = {
    "aiot-gateway": "gateway",
    "aiot-device-service": "deviceService",
    "aiot-auth-service": "authService",
    "aiot-home-service": "homeService",
    "aiot-rule-engine": "ruleEngine",
    "aiot-shadow-service": "shadowService",
    "aiot-mqtt-adapter": "mqttAdapter",
    "aiot-data-parser": "dataParser",
}


def load_ssot():
    with open(SSOT_PATH, encoding="utf-8") as f:
        return json.load(f)


def service_map(ssot):
    return {s["name"]: s for s in ssot["services"]}


_GATES_CACHE = None


def load_gates():
    """治理口径 SSOT（成熟度词表 + 已登记职责偏差）。延迟加载并缓存。"""
    global _GATES_CACHE
    if _GATES_CACHE is None:
        with open(GATES_PATH, encoding="utf-8") as f:
            _GATES_CACHE = json.load(f)
    return _GATES_CACHE


def _maturity_tokens():
    return load_gates().get("drift", {}).get("maturity_tokens", {})


def _gap_map():
    """{service: [gap_id, ...]}——从 SSOT 取『已登记的职责已知偏差』。"""
    out = {}
    for it in load_gates().get("drift", {}).get("responsibility_known_gaps", []):
        out.setdefault(it["service"], []).append(it["id"])
    return out


def _scan_blocks(text, indent=2):
    """逐行返回 (行号, 顶层缩进键, 块文本)。键以 indent 空格缩进且下一行更深缩进视为块起点。"""
    lines = text.split("\n")
    for i, line in enumerate(lines):
        stripped = line.lstrip(" ")
        level = len(line) - len(stripped)
        if level == indent and stripped and not stripped.startswith("-") and not stripped.startswith("#"):
            if stripped.endswith(":"):
                yield i, stripped[:-1], lines
            elif stripped and not stripped.endswith(":"):
                # 无冒号的缩进键（如 compose 的裸 key），同样视作锚点
                yield i, stripped, lines


def _replace_in_block(lines, start_idx, key, regex, repl):
    """在从 start_idx 开始的块内（到下一个 indent==2 行为止）应用 regex 替换。返回 (新行列表, 替换次数, 错误)。"""
    n = 0
    err = ""
    # 定位块结束：下一个缩进<=2 且非空行
    end = len(lines)
    for j in range(start_idx + 1, len(lines)):
        s = lines[j].lstrip(" ")
        lvl = len(lines[j]) - len(s)
        if s and lvl <= 2:
            end = j
            break
    found = False
    for j in range(start_idx, end):
        new, c = regex.subn(repl, lines[j])
        if c:
            found = True
            n += c
            lines[j] = new
    if not found:
        err = f"块内未匹配到目标行: {key}"
    return lines, n, err


def fix_compose_server_port(text, svc_map):
    """compose 全量定义（docker-compose.yml / compose.base.yml）：在服务块内修正 SERVER_PORT。"""
    lines = text.split("\n")
    changed = False
    errors = []
    for name, svc in svc_map.items():
        port = svc["port"]
        target = None
        for i, line in enumerate(lines):
            s = line.lstrip(" ")
            lvl = len(line) - len(s)
            if lvl == 2 and s == name + ":":
                target = i
                break
        if target is None:
            errors.append(f"compose: 未找到服务块 {name}")
            continue
        rx = re.compile(r"(SERVER_PORT:\s*)\d+")
        for j in range(target, len(lines)):
            s = lines[j].lstrip(" ")
            lvl = len(lines[j]) - len(s)
            if j > target and s and lvl <= 2:
                break
            new, c = rx.subn(r"\g<1>%d" % port, lines[j])
            if c:
                if new != lines[j]:
                    changed = True
                lines[j] = new
    return "\n".join(lines), changed, errors


def fix_k8s_port(text, svc_map):
    """k8s values.yaml：在 services.<key> 块内修正 port（整数，区别于 endpoints 的带引号端口）。"""
    lines = text.split("\n")
    changed = False
    errors = []
    for name, svc in svc_map.items():
        key = K8S_KEYS[name]
        port = svc["port"]
        target = None
        for i, line in enumerate(lines):
            s = line.lstrip(" ")
            lvl = len(line) - len(s)
            if lvl == 2 and s == key + ":":
                target = i
                break
        if target is None:
            errors.append(f"k8s: 未找到服务块 {key}")
            continue
        rx = re.compile(r"(\bport:\s*)\d+")
        matched = False
        for j in range(target, len(lines)):
            s = lines[j].lstrip(" ")
            lvl = len(lines[j]) - len(s)
            if j > target and s and lvl <= 2:
                break
            new, c = rx.subn(r"\g<1>%d" % port, lines[j])
            if c:
                matched = True
                if new != lines[j]:
                    changed = True
                lines[j] = new
        if not matched:
            errors.append(f"k8s: 服务块 {key} 内未找到 port")
    return "\n".join(lines), changed, errors


def fix_overlay_ports(text, svc_map, env_conf=None, host_ports=None):
    """compose overlay（dev/staging/prod/ci）：修正业务服务 ports 行 host:container。"""
    lines = text.split("\n")
    changed = False
    errors = []
    # 本 overlay 需要暴露的业务服务集合
    if host_ports:
        expose = set(host_ports.keys()) & set(svc_map.keys())
    else:
        expose = set((env_conf or {}).get("expose", [])) & set(svc_map.keys())
    for name in expose:
        port = svc_map[name]["port"]
        host = port
        if host_ports and name in host_ports:
            host = host_ports[name]
        target = None
        for i, line in enumerate(lines):
            s = line.lstrip(" ")
            lvl = len(line) - len(s)
            if lvl == 2 and s == name + ":":
                target = i
                break
        if target is None:
            errors.append(f"overlay: 未找到服务块 {name}")
            continue
        rx = re.compile(r'(\s+-\s+")\d+:\d+(")')
        matched = False
        for j in range(target, len(lines)):
            s = lines[j].lstrip(" ")
            lvl = len(lines[j]) - len(s)
            if j > target and s and lvl <= 2:
                break
            new, c = rx.subn(lambda m: f'{m.group(1)}{host}:{port}{m.group(2)}', lines[j])
            if c:
                matched = True
                if new != lines[j]:
                    changed = True
                lines[j] = new
        if not matched:
            errors.append(f"overlay: 服务块 {name} 内未找到 ports")
    return "\n".join(lines), changed, errors


def _render_table(svc_map, compact):
    """渲染 2 列端口表（左 4 服务，右 4 服务）。compact=True 紧凑，False 对齐。"""
    names = list(svc_map.keys())
    left = names[:4]
    right = names[4:]
    if compact:
        header = "| 服务 | 端口 | 服务 | 端口 |"
        sep = "|---|---|---|---|"
        rows = [
            f"| {left[i]} | {svc_map[left[i]]['port']} | {right[i]} | {svc_map[right[i]]['port']} |"
            for i in range(4)
        ]
    else:
        header = "| 服务                  | 端口   | 服务                  | 端口   |"
        sep = "| ------------------- | ---- | ------------------- | ---- |"
        rows = [
            f"| {left[i]:<20} | {svc_map[left[i]]['port']:<5} | {right[i]:<20} | {svc_map[right[i]]['port']:<5} |"
            for i in range(4)
        ]
    return [header, sep] + rows


def _rewrite_region(text, region, new_block):
    """重写 <!-- AIOT-GEN: region --> ... <!-- AIOT-GEN-END: region --> 标记区内容。"""
    begin = re.compile(r"<!--\s*AIOT-GEN:\s*%s\s*-->" % re.escape(region))
    end = re.compile(r"<!--\s*AIOT-GEN-END:\s*%s\s*-->" % re.escape(region))
    lines = text.split("\n")
    b = e = None
    for i, line in enumerate(lines):
        if begin.search(line):
            b = i
        if end.search(line):
            e = i
            break
    if b is None or e is None or b >= e:
        return text, False, [f"未找到 AIOT-GEN {region} 标记区"]
    new_lines = lines[:b + 1] + new_block + lines[e:]
    new_text = "\n".join(new_lines)
    return new_text, new_text != text, []


def fix_markdown_table(text, svc_map, compact):
    """文档端口表：重写 AIOT-GEN 标记区内的表格。"""
    new_text, changed, errs = _rewrite_region(text, "port-table", _render_table(svc_map, compact))
    if errs:
        return text, False, [f"markdown: {e}" for e in errs]
    return new_text, changed, []


def _render_service_table(svc_map):
    """渲染 architecture-map §1 四列表（服务|端口|职责|成熟度）。

    职责列尾缀已登记的 [gap:<id>] 标注（来源 = gates.json.drift.responsibility_known_gaps）——
    治理诚实性：门禁绿 ≠ 事实对，已知语义偏差必须在文档可见标注。
    """
    tokens = _maturity_tokens()
    gaps = _gap_map()
    rows = ["| 服务 | 端口 | 职责 | 成熟度 |", "|---|---|---|---|"]
    for name, svc in svc_map.items():
        resp = svc.get("responsibility", "")
        for gid in gaps.get(name, []):
            resp += f" [gap:{gid}]"
        mat = tokens.get(svc.get("maturity"), {}).get("architecture-map", svc.get("maturity", ""))
        rows.append(f"| {name} | {svc['port']} | {resp} | {mat} |")
    return rows


def fix_service_table(text, svc_map):
    """architecture-map §1 服务表（服务/端口/职责/成熟度）：由 services.json 派生，禁手改。"""
    return _rewrite_region(text, "service-table", _render_service_table(svc_map))


def _render_readme_status(svc_map):
    """渲染 README『项目状态』分组（按 services.json maturity → readme token 分组）。"""
    tokens = _maturity_tokens()
    groups = {}
    for svc in svc_map.values():
        label = tokens.get(svc.get("maturity"), {}).get("readme")
        if not label:
            continue
        groups.setdefault(label, []).append(f"`{svc['name']}`")
    return [f"- {label}：{'、'.join(names)}" for label, names in groups.items()]


def fix_readme_status(text, svc_map):
    """README『项目状态』分组：由 services.json maturity 派生，禁手改。"""
    return _rewrite_region(text, "readme-status", _render_readme_status(svc_map))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true", help="仅校验，漂移则退出码 1")
    args = ap.parse_args()

    ssot = load_ssot()
    svc_map = service_map(ssot)
    envs = ssot["environments"]

    targets = [
        # (文件路径, 修正函数, 参数)
        (os.path.join(ROOT, "docker-compose.yml"), fix_compose_server_port, {}),
        (os.path.join(ROOT, "compose", "compose.base.yml"), fix_compose_server_port, {}),
        (os.path.join(ROOT, "k8s", "helm", "values.yaml"), fix_k8s_port, {}),
        (os.path.join(ROOT, "compose", "compose.dev.yml"), fix_overlay_ports, {"env_conf": envs["dev"]}),
        (os.path.join(ROOT, "compose", "compose.staging.yml"), fix_overlay_ports, {"env_conf": envs["staging"]}),
        (os.path.join(ROOT, "compose", "compose.prod.yml"), fix_overlay_ports, {"env_conf": envs["prod"]}),
        (os.path.join(ROOT, "docker-compose.ci.yml"), fix_overlay_ports, {"host_ports": envs["ci"]["host_ports"]}),
        (os.path.join(ROOT, ".trae", "checklists", "RELEASE_ROLLBACK_LOOP.md"), fix_markdown_table, {"compact": False}),
        (os.path.join(ROOT, ".trae", "knowledge", "architecture-map.md"), fix_service_table, {}),
        (os.path.join(ROOT, "README.md"), fix_readme_status, {}),
    ]
    # 本机 Skill 文档（CI 沙箱不存在则跳过）
    skill = os.path.expanduser("~/.trae/skills/aiot-remote-dev/SKILL.md")
    if os.path.exists(skill):
        targets.append((skill, fix_markdown_table, {"compact": True}))

    all_errors = []
    drifted = False
    for path, fn, kw in targets:
        if not os.path.exists(path):
            all_errors.append(f"文件不存在: {path}")
            continue
        with open(path, encoding="utf-8") as f:
            text = f.read()
        new_text, changed, errors = fn(text, svc_map, **kw)
        all_errors.extend([f"{os.path.relpath(path, ROOT)}: {e}" for e in errors])
        if changed:
            drifted = True
            if args.check:
                print(f"[DRIFT] {os.path.relpath(path, ROOT)}")
            else:
                with open(path, "w", encoding="utf-8") as f:
                    f.write(new_text)
                print(f"[FIXED] {os.path.relpath(path, ROOT)}")

    if all_errors:
        print("生成器错误：", file=sys.stderr)
        for e in all_errors:
            print(f"  - {e}", file=sys.stderr)
        sys.exit(2)

    if args.check and drifted:
        print("拓扑漂移：存在端口副本与 SSOT 不一致，请运行 `python3 scripts/gen_topology.py` 修正。", file=sys.stderr)
        sys.exit(1)

    if args.check:
        print("topology OK: 所有端口副本与 SSOT 一致")
    else:
        print("topology 已同步（无漂移）" if not drifted else "topology 已修正")


if __name__ == "__main__":
    main()
