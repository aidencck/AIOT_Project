"""AI Vibe 治理 SSOT 读取与共享扫描逻辑（单一事实源）。

被 check_vibe_gates.sh / check_spec_review_gate.sh 共同引用，
避免同一门禁口径（阈值 / 模糊词表 / 扫描范围 / 边界类 glob）在多处脚本重复实现。
对应 PERF_INDICATORS 指标 #3「口径漂移度 = 0」。
"""
import json
import re
from datetime import date, datetime, timezone
from pathlib import Path

SSOT_RELPATH = ".trae/governance/gates.json"

# 模糊词表命中豁免：结构化豁免区标记，必须带 reason + review-by 且未过期才生效
_EXEMPT_START = re.compile(r"vibe:fuzzy-exempt-start(?P<attrs>[^>]*)")
_EXEMPT_END = "vibe:fuzzy-exempt-end"
_ATTR = re.compile(r'(reason|review-by)\s*=\s*"([^"]*)"')
# 引号内文本视作「元引用」（如「禁止使用感觉/大概」），不计入模糊命中
_QUOTED = re.compile(r"[「『\"“'][^」』\"”']*[」』\"”']")


def repo_root(start=None):
    """从给定路径向上定位含 SSOT 的仓库根。"""
    p = Path(start or __file__).resolve()
    for cand in [p, *p.parents]:
        if (cand / SSOT_RELPATH).exists():
            return cand
    raise FileNotFoundError(f"未找到 {SSOT_RELPATH}（SSOT）")


def load(root):
    """加载 SSOT 门禁配置。"""
    return json.loads((Path(root) / SSOT_RELPATH).read_text(encoding="utf-8"))


def compile_lexicon(ssot):
    """把 SSOT 词表编译为单一正则。"""
    pats = ssot["fuzzy_lexicon"]
    return re.compile("|".join(f"(?:{p})" for p in pats))


def _parse_exempt(attrs):
    d = dict(_ATTR.findall(attrs or ""))
    return d.get("reason"), d.get("review-by")


def _exempt_is_valid(reason, review_by, today):
    if not reason or not review_by:
        return False
    try:
        return date.fromisoformat(review_by) >= today
    except ValueError:
        return False


def fuzzy_scan(root, ssot=None, today=None):
    """扫描模糊门禁命中与有效豁免区计数。

    返回 (hits, exempt)：
      hits   = [{"file", "line", "text"}]  门禁区模糊命中（未豁免）
      exempt = [{"file", "line", "reason", "review_by"}]  有效豁免区（观察项，需计数跟踪）

    规则：
      - 豁免区标记必须含 reason + review-by="YYYY-MM-DD" 且未过期，否则不生效（内容计入命中）；
      - 引号内文本（「…」『…』"…"）为元引用，不计入命中。
    """
    root = Path(root)
    ssot = ssot or load(root)
    rx = compile_lexicon(ssot)
    today = today or datetime.now(timezone.utc).date()

    targets = []
    for pat in ssot["fuzzy_scan_targets"]:
        targets += sorted((root / ".trae").glob(pat))

    hits, exempt = [], []
    for f in targets:
        if not f.is_file():
            continue
        exempt_open = False
        for i, line in enumerate(f.read_text(encoding="utf-8", errors="ignore").splitlines(), 1):
            m = _EXEMPT_START.search(line)
            if m:
                reason, review_by = _parse_exempt(m.group("attrs"))
                if _exempt_is_valid(reason, review_by, today):
                    exempt_open = True
                    exempt.append({
                        "file": str(f.relative_to(root)), "line": i,
                        "reason": reason, "review_by": review_by,
                    })
                # 非法（缺字段/已过期）豁免不开启，其内容照常计入命中
                continue
            if _EXEMPT_END in line:
                exempt_open = False
                continue
            if exempt_open:
                continue
            if rx.search(_QUOTED.sub("", line)):
                hits.append({"file": str(f.relative_to(root)), "line": i, "text": line.strip()})
    return hits, exempt


def _glob_to_re(g):
    i, n, out = 0, len(g), ""
    while i < n:
        if g.startswith("**/", i):
            out += "(?:.*/)?"
            i += 3
        elif g.startswith("**", i):
            out += ".*"
            i += 2
        elif g[i] == "*":
            out += "[^/]*"
            i += 1
        elif g[i] == "?":
            out += "[^/]"
            i += 1
        else:
            out += re.escape(g[i])
            i += 1
    return re.compile("^" + out + "$")


def classify_boundary(files, ssot):
    """按 SSOT 边界类 glob 判定给定文件列表中哪些属边界类（鉴权/越权/幂等/迁移/跨服务契约）。"""
    globs = ssot["spec_review"]["boundary_globs"]
    matchers = [_glob_to_re(g) for g in globs]
    out = []
    for f in files:
        f = f.strip()
        if not f:
            continue
        if any(m.match(f) for m in matchers):
            out.append(f)
    return out
