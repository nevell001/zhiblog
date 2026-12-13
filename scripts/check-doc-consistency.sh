#!/usr/bin/env bash
# ZhiBlog 文档↔代码一致性校验（可重复执行，只读，不联网，无第三方依赖）
#
# 校验 5 类声明：
#   1. 版本号      README / AGENTS.md / CLAUDE.md / docs/VERSION_MANAGEMENT.md ↔
#                  pom.xml <version>/<app.version>、4 个子模块 parent、RuoYiConfig 兜底、
#                  zhi-ui/package.json、package-lock.json 两处、docker-compose.release.yml 镜像 tag、
#                  .workflow/ReleasePipeline.yml 版本化字段、docs/releases 发行说明
#   2. 后端端点    README / AGENTS.md / CLAUDE.md / docs/DEPLOYMENT_RELEASE.md 里的路径 ↔
#                  Java 控制器 @RequestMapping + @GetMapping/@PostMapping 拼装
#   3. 功能开关    AGENTS.md / CLAUDE.md 列出的 blog_setting 键 ↔ sql/00_init_database.sql 种子 + 代码读取
#   4. 目录结构    README「项目结构」↔ 真实存在的目录/文件
#   5. 环境变量    .env.example ↔ application*.yml / @Value / docker-compose / 前端；反向查缺失
#
# 用法：
#   bash scripts/check-doc-consistency.sh          # 在仓库根目录或任意目录执行
#   bash scripts/check-doc-consistency.sh --strict # P0/P1 才算失败（CI 用）
#
# 退出码：0 = 全部一致；1 = 存在不一致；2 = 环境问题（缺 python3 / 不在仓库根）
#
# 输出：每个不一致项一行「文件:行号  声明  实际」，末尾汇总计数。

set -uo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
PY="${SCRIPT_DIR}/_doc_consistency.py"

STRICT=0
for arg in "$@"; do
  case "${arg}" in
    --strict) STRICT=1 ;;
    -h|--help) sed -n "2,22p" "${BASH_SOURCE[0]}" | sed "s/^# \{0,1\}//"; exit 0 ;;
    *) echo "未知参数：${arg}（支持 --strict / -h）" >&2; exit 2 ;;
  esac
done

if ! command -v python3 >/dev/null 2>&1; then
  echo "需要 python3（仅用标准库）" >&2
  exit 2
fi

if [[ ! -f "${REPO_ROOT}/pom.xml" ]]; then
  echo "未在 ${REPO_ROOT} 找到 pom.xml，请在仓库根目录下运行" >&2
  exit 2
fi

cd "${REPO_ROOT}" || exit 2

# 关掉 .pyc 生成，避免在仓库里留下 __pycache__
export PYTHONDONTWRITEBYTECODE=1
export DOC_CHECK_ROOT="${REPO_ROOT}"

echo "== 文档一致性校验 @ ${REPO_ROOT} =="
OUTPUT="$(python3 "${PY}" 2>&1)"
STATUS=$?
printf "%s\n" "${OUTPUT}"

if [[ ${STATUS} -eq 2 ]]; then
  exit 2
fi

if [[ ${STRICT} -eq 1 ]]; then
  # CI 用法：只把 P0/P1 当作失败（P2/P3 需人工判断，不阻断）
  if printf "%s\n" "${OUTPUT}" | grep -qE "^\[P[01]\]"; then
    echo ""
    echo "结论：存在 P0/P1 不一致（--strict）"
    exit 1
  fi
  echo ""
  echo "结论：无 P0/P1 不一致（--strict 通过；P2/P3 见上方提示）"
  exit 0
fi

if [[ ${STATUS} -ne 0 ]]; then
  echo ""
  echo "结论：发现不一致，详见上方清单"
  exit 1
fi

echo ""
echo "结论：文档与代码一致"
exit 0
