#!/usr/bin/env bash
#
# sync_remote_dev_skill.sh — 由仓库 SSOT 生成 aiot-remote-dev Skill 本机副本
#
# 目的：消灭 aiot-remote-dev 仓库版（SSOT）与本机版（~/.trae/skills）双副本的
#       人工同步漂移。改动只改仓库版，本机版由本脚本生成，禁止手工编辑本机版。
# 单一事实源：`.trae/skills/aiot-remote-dev/SKILL.md`（见 .trae/sources/INDEX.md）。
#
# 用法：bash scripts/sync_remote_dev_skill.sh [--check]
#   --check  仅校验 diff（漂移则退出码 1），不写文件
# 退出码：0=一致/已同步；1=存在漂移（--check 模式）或源缺失
#
set -Eeuo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SRC="$ROOT/.trae/skills/aiot-remote-dev/SKILL.md"
DST_DIR="${HOME}/.trae/skills/aiot-remote-dev"
DST="$DST_DIR/SKILL.md"

CHECK=0
[ "${1:-}" = "--check" ] && CHECK=1

if [ ! -f "$SRC" ]; then
  echo "[ERROR] 仓库 SSOT 缺失: $SRC" >&2
  exit 1
fi

if [ ! -f "$DST" ]; then
  if [ "$CHECK" -eq 1 ]; then
    echo "[DRIFT] 本机副本缺失: $DST" >&2
    exit 1
  fi
  mkdir -p "$DST_DIR"
  cp "$SRC" "$DST"
  echo "[OK] 本机副本不存在，已由 SSOT 生成: $DST"
  exit 0
fi

if diff -q "$SRC" "$DST" >/dev/null 2>&1; then
  echo "[OK] 本机副本与 SSOT 一致（diff=0）"
  exit 0
fi

if [ "$CHECK" -eq 1 ]; then
  echo "[DRIFT] 本机副本与 SSOT 漂移：$DST" >&2
  echo "        修复：bash scripts/sync_remote_dev_skill.sh" >&2
  exit 1
fi

cp "$SRC" "$DST"
echo "[OK] 已由 SSOT 重新生成本机副本: $DST"
diff -q "$SRC" "$DST" >/dev/null && echo "[OK] diff=0 校验通过"
