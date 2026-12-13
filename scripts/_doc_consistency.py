# -*- coding: utf-8 -*-
"""
ZhiBlog 文档↔代码一致性检查（由 scripts/check-doc-consistency.sh 调用）

检查 5 类：
  1. 版本号      README / AGENTS.md / CLAUDE.md / docs/VERSION_MANAGEMENT.md 的版本声明
                 ↔ pom.xml <version>/<app.version>、4 个子模块 parent、RuoYiConfig 兜底、
                   zhi-ui/package.json、package-lock.json 两处、docker-compose.release.yml 镜像 tag、
                   .workflow/ReleasePipeline.yml 版本化字段、docs/releases 发行说明
  2. 后端端点    README / AGENTS.md / CLAUDE.md / docs/DEPLOYMENT_RELEASE.md 里提到的后端路径
                 ↔ Java 控制器 @RequestMapping + @GetMapping/@PostMapping 拼装
  3. 功能开关    AGENTS.md / CLAUDE.md 列出的 blog_setting 键
                 ↔ sql/00_init_database.sql 种子 + 代码实际读取
  4. 目录结构    README「项目结构」列出的目录/文件 ↔ 真实存在
  5. 环境变量    .env.example 声明的变量 ↔ 配置/代码/compose 引用；反向：代码引用但缺失

输出：每个不一致项一行「文件:行号  声明  实际」，末尾汇总计数。
全一致返回 0，否则返回 1；脚本自身环境问题返回 2。只读、不联网、无第三方依赖。
"""

import os
import re
import sys

ROOT = os.environ.get("DOC_CHECK_ROOT") or os.getcwd()
MAX_FILE_BYTES = 2 * 1024 * 1024

GLOBAL_IGNORE_DIRS = {
    "node_modules", ".git", "target", "dist", ".yarn", ".pnpm-store",
    ".idea", ".vscode", ".sonarlint", ".scratch", "logs", "backup", "uploadPath",
}

SUB_MODULES = ["zhi-common", "zhi-system", "zhi-framework", "zhi-admin"]


class Checker:
    def __init__(self):
        self.results = []
        self.skipped = []

    def add(self, severity, file, line, doc, actual, check):
        self.results.append((severity, file, str(line), doc, actual, check))

    def skip(self, reason):
        self.skipped.append(reason)

    def abspath(self, rel):
        return os.path.join(ROOT, rel)

    def exists(self, rel):
        return os.path.exists(self.abspath(rel))

    def read_text(self, rel):
        path = self.abspath(rel)
        if not os.path.isfile(path):
            return None
        try:
            if os.path.getsize(path) > MAX_FILE_BYTES:
                return None
            with open(path, "r", encoding="utf-8", errors="replace") as fh:
                return fh.read()
        except OSError:
            return None

    def read_lines(self, rel):
        text = self.read_text(rel)
        return [] if text is None else text.splitlines()

    def grep(self, rel, pattern, flags=0):
        rx = re.compile(pattern, flags)
        out = []
        for i, line in enumerate(self.read_lines(rel), start=1):
            if rx.search(line):
                out.append((i, line))
        return out

    def walk_files(self, start_rel, exts, skip_dirs=None):
        skip = set(GLOBAL_IGNORE_DIRS)
        if skip_dirs:
            skip |= set(skip_dirs)
        base = self.abspath(start_rel)
        if not os.path.isdir(base):
            return []
        found = []
        for dirpath, dirnames, filenames in os.walk(base):
            dirnames[:] = sorted(d for d in dirnames if d not in skip)
            for name in sorted(filenames):
                if os.path.splitext(name)[1] in exts:
                    full = os.path.join(dirpath, name)
                    found.append(os.path.relpath(full, ROOT).replace(os.sep, "/"))
        return found


def verkey(v):
    return tuple(int(x) for x in re.findall(r"\d+", v)[:3])


def pom_first_version(ck, rel):
    for i, line in enumerate(ck.read_lines(rel), start=1):
        m = re.search(r"<version>([^<]+)</version>", line)
        if m:
            return i, m.group(1).strip()
    return None


def pom_parent_version(ck, rel):
    in_parent = False
    for i, line in enumerate(ck.read_lines(rel), start=1):
        if "<parent>" in line:
            in_parent = True
        if in_parent:
            m = re.search(r"<version>([^<]+)</version>", line)
            if m:
                return i, m.group(1).strip()
        if "</parent>" in line:
            in_parent = False
    return None

# ==========================================================================
# 1. 版本号
# ==========================================================================
DOC_VERSION_RULES = [
    ("README.md", r"^##\s*\S*\s*最近更新\s*\(v?(\d+\.\d+\.\d+)\)", "最近更新标题"),
    ("README.md", r"当前版本\**\s*[:：]\s*\**v?(\d+\.\d+\.\d+)", "项目信息/当前版本"),
    ("AGENTS.md", r"Current version:\s*v?(\d+\.\d+\.\d+)", "开头版本声明"),
    ("CLAUDE.md", r"\*\*Current Version\*\*\s*:\s*v?(\d+\.\d+\.\d+)", "开头版本声明"),
    ("CLAUDE.md", r"aligned with the backend\s*\(currently\s*v?(\d+\.\d+\.\d+)\)", "版本段落"),
    ("docs/VERSION_MANAGEMENT.md", r"\*\*当前版本\*\*\s*[:：]\s*`?v?(\d+\.\d+\.\d+)`?", "当前版本"),
    ("docs/VERSION_MANAGEMENT.md", r"当前均为\s*v?(\d+\.\d+\.\d+)", "FAQ 当前版本"),
]


def check_versions(ck):
    name = "版本号"
    root_pom = pom_first_version(ck, "pom.xml")
    if not root_pom:
        ck.add("P0", "pom.xml", 1, "根 POM <version>", "未找到", name)
        return
    pom_line, pom_ver = root_pom

    app_hits = ck.grep("pom.xml", r"<app\.version>([^<]+)</app\.version>")
    for ln, line in app_hits:
        val = re.search(r"<app\.version>([^<]+)</app\.version>", line).group(1).strip()
        if val != pom_ver:
            ck.add("P0", "pom.xml", ln, "<app.version>%s</app.version>" % val,
                   "根 POM <version>=%s（pom.xml:%d）" % (pom_ver, pom_line), name)
    if not app_hits:
        ck.add("P0", "pom.xml", 1, "<app.version>", "缺失", name)

    for mod in SUB_MODULES:
        rel = "%s/pom.xml" % mod
        got = pom_parent_version(ck, rel)
        if not got:
            ck.add("P0", rel, 1, "<parent><version>", "缺失", name)
            continue
        ln, val = got
        if val != pom_ver:
            ck.add("P0", rel, ln, "<parent><version>%s</version>" % val,
                   "根 POM <version>=%s" % pom_ver, name)

    cfg = "zhi-common/src/main/java/com/zhi/common/config/RuoYiConfig.java"
    hits = ck.grep(cfg, r"ruoyi\.version:([0-9][0-9.]*)")
    if not hits:
        ck.add("P0", cfg, 1, "${ruoyi.version:...} 兜底", "未找到", name)
    for ln, line in hits:
        val = re.search(r"ruoyi\.version:([0-9][0-9.]*)", line).group(1)
        if val != pom_ver:
            ck.add("P0", cfg, ln, "ruoyi.version:%s" % val,
                   "根 POM <version>=%s" % pom_ver, name)

    for rel in ["zhi-admin/src/main/resources/application.yml",
                "zhi-admin/src/main/resources/application-prod.yml"]:
        for ln, line in ck.grep(rel, r"^\s*version:\s*(.+)$"):
            val = line.split(":", 1)[1].strip().split("#")[0].strip()
            if val != "@app.version@" and "version" not in val:
                ck.add("P1", rel, ln, "ruoyi.version=%s" % val,
                       "应为 @app.version@（Maven 资源过滤）", name)

    pkg = "zhi-ui/package.json"
    pkg_ver = None
    for ln, line in ck.grep(pkg, r'^\s*"version"\s*:\s*"([^"]+)"'):
        pkg_ver = re.search(r'"version"\s*:\s*"([^"]+)"', line).group(1)
        if pkg_ver != pom_ver:
            ck.add("P0", pkg, ln, '"version": "%s"' % pkg_ver,
                   "根 POM <version>=%s" % pom_ver, name)
        break
    if pkg_ver is None:
        ck.add("P1", pkg, 1, "package.json version", "未找到", name)

    lock = "zhi-ui/package-lock.json"
    lock_lines = ck.read_lines(lock)
    if not lock_lines:
        ck.add("P1", lock, 1, "package-lock.json", "缺失", name)
    else:
        root_idx = None
        for i, line in enumerate(lock_lines, start=1):
            if re.search(r'^\s*"version"\s*:\s*"([^"]+)"', line):
                root_idx = i
                break
        pkg_idx = None
        for i, line in enumerate(lock_lines[(root_idx or 0):(root_idx or 0) + 12], start=(root_idx or 0) + 1):
            if re.search(r'^\s{4,}"version"\s*:\s*"([^"]+)"', line):
                pkg_idx = i
                break
        if root_idx:
            val = re.search(r'"version"\s*:\s*"([^"]+)"', lock_lines[root_idx - 1]).group(1)
            if val != pom_ver:
                ck.add("P0", lock, root_idx, '根 "version"="%s"' % val,
                       "根 POM <version>=%s" % pom_ver, name)
            if pkg_ver and val != pkg_ver:
                ck.add("P1", lock, root_idx, "lock 根 version=%s" % val,
                       "package.json version=%s" % pkg_ver, name)
        else:
            ck.add("P1", lock, 1, '根 "version" 字段', "未找到", name)
        if pkg_idx:
            val = re.search(r'"version"\s*:\s*"([^"]+)"', lock_lines[pkg_idx - 1]).group(1)
            if val != pom_ver:
                ck.add("P0", lock, pkg_idx, 'packages[""].version="%s"' % val,
                       "根 POM <version>=%s" % pom_ver, name)
        else:
            ck.add("P1", lock, 1, 'packages[""].version 字段', "未找到", name)

    comp = "docker-compose.release.yml"
    for ln, line in ck.grep(comp, r"^\s*image:\s*[^\s#]+"):
        val = line.split("image:", 1)[1].strip().split("#")[0].strip()
        if ":" not in val:
            ck.add("P3", comp, ln, "image %s（无 tag）" % val, "应用镜像应打版本 tag %s" % pom_ver, name)
            continue
        repo, tag = val.rsplit(":", 1)
        if repo.split("/")[-1].startswith("zhiblog"):
            if tag != pom_ver:
                ck.add("P1", comp, ln, "image %s（tag=%s）" % (val, tag),
                       "本项目镜像 tag 必须等于根 POM <version>=%s" % pom_ver, name)

    wp = ".workflow/ReleasePipeline.yml"
    semver_rx = re.compile(r"(?<![\w.])\d+\.\d+\.\d+(?:\.\d+)?(?![\w.])")
    wp_lines = ck.read_lines(wp)
    if not wp_lines:
        ck.add("P1", wp, 1, "ReleasePipeline.yml", "缺失", name)
    for i, line in enumerate(wp_lines, start=1):
        stripped = line.strip()
        found = [m.group(0) for m in semver_rx.finditer(stripped) if m.group(0) != pom_ver]
        if not found:
            continue
        if stripped.startswith("#") and not re.search(r"(node|jdk|npm|maven)[^ ]{0,4}\d+\.\d+", stripped, re.I):
            ck.add("P3", wp, i, "注释里的写死版本号 %s" % ", ".join(found),
                   "流水线应不依赖具体版本（当前 %s）；注释不影响构建，但会过期" % pom_ver, name)
        elif "version" in stripped.lower() and not re.search(
                r"(maven|node|jdk|npm|java|spring|python|go)[A-Za-z]*Version", stripped) and "version.env" not in stripped:
            ck.add("P1", wp, i, "版本化字段 %s" % ", ".join(found),
                   "根 POM <version>=%s" % pom_ver, name)

    for rel, pattern, label in DOC_VERSION_RULES:
        hits = ck.grep(rel, pattern)
        if not hits:
            ck.skip("%s 未匹配到「%s」声明（文档格式变动？）" % (rel, label))
            continue
        for ln, line in hits:
            val = re.search(pattern, line).group(1)
            if val != pom_ver:
                ck.add("P1", rel, ln, "声明 %s = v%s" % (label, val),
                       "根 POM <version>=%s" % pom_ver, name)

    for ln, line in ck.grep("README.md", r"^###\s+v(\d+\.\d+\.\d+)"):
        val = re.search(r"^###\s+v(\d+\.\d+\.\d+)", line).group(1)
        if verkey(val) > verkey(pom_ver):
            ck.add("P1", "README.md", ln, "版本历史 v%s" % val,
                   "高于当前版本 %s" % pom_ver, name)

    rel_dir = "docs/releases"
    for ln, line in ck.grep("README.md", r"docs/releases/v\d+\.\d+\.\d+\.md"):
        for m in re.finditer(r"docs/releases/(v\d+\.\d+\.\d+\.md)", line):
            target = "%s/%s" % (rel_dir, m.group(1))
            if not ck.exists(target):
                ck.add("P1", "README.md", ln, "链接 %s" % target, "文件不存在", name)

    cur_file = "%s/v%s.md" % (rel_dir, pom_ver)
    if not ck.exists(cur_file):
        ck.add("P1", cur_file, 1, "当前版本 %s 的发行说明 v%s.md" % (pom_ver, pom_ver), "缺失", name)
    else:
        for ln, line in ck.grep(cur_file, r"(?:^#\s*|^##\s*)[^\n]*?v?(\d+\.\d+\.\d+)")[:2]:
            val = re.search(r"(\d+\.\d+\.\d+)", line).group(1)
            if line.lstrip().startswith("#") and val != pom_ver:
                ck.add("P2", cur_file, ln, "发行说明标题版本 %s" % val, "文件名 v%s" % pom_ver, name)
                break

    vm = "docs/VERSION_MANAGEMENT.md"
    pom_lines = ck.read_lines("pom.xml")
    pkglines = ck.read_lines("zhi-ui/package.json")
    locklines = ck.read_lines("zhi-ui/package-lock.json")
    for i, line in enumerate(ck.read_lines(vm), start=1):
        for m in re.finditer(r"第\s*(\d+)\s*行", line):
            tln = int(m.group(1))
            if "pom.xml" in line and tln - 1 < len(pom_lines):
                t = pom_lines[tln - 1]
                if not re.search(r"<version>|<app\.version>", t):
                    ck.add("P3", vm, i, "声明 pom.xml 第 %d 行是版本行" % tln,
                           "实际：%s" % t.strip()[:60], name)
        for m in re.finditer(r"(\d+)s\|\"version\": \"\$\{OLD\}", line):
            tln = int(m.group(1))
            for rel, lns in (("zhi-ui/package.json", pkglines), ("zhi-ui/package-lock.json", locklines)):
                if tln - 1 < len(lns) and '"version"' not in lns[tln - 1]:
                    ck.add("P3", vm, i, "声明 %s 第 %d 行是 version 行" % (rel, tln),
                           "实际：%s" % lns[tln - 1].strip()[:60], name)
        for m in re.finditer(r"parent 版本（各自第\s*(\d+)\s*行）", line):
            tln = int(m.group(1))
            for mod in SUB_MODULES:
                lns = ck.read_lines("%s/pom.xml" % mod)
                if tln - 1 < len(lns) and "<version>" not in lns[tln - 1]:
                    ck.add("P3", vm, i, "声明子模块 parent 版本在第 %d 行" % tln,
                           "%s/pom.xml:%d 实际为 %s" % (mod, tln, lns[tln - 1].strip()[:40]), name)

# ==========================================================================
# 2. 后端端点
# ==========================================================================
ANNOT_RX = re.compile(r"^@(Request|Get|Post|Put|Delete|Patch)Mapping\s*\((.*)$")
DOC_ENDPOINT_FILES = ["README.md", "AGENTS.md", "CLAUDE.md", "docs/DEPLOYMENT_RELEASE.md"]

# 非控制器映射、但文档里合法存在的路径前缀（Actuator base-path 等），不参与端点比对
SPECIAL_PATH_PREFIXES = (
    "/manage",   # Actuator base-path /manage/actuator（management.endpoints.web.base-path）
)
# 文档明确标注「已下线/已移除」的路径，交给反向检查
REMOVED_PATHS = ("/blog/auth/login",)

NON_ENDPOINT_PREFIXES = (
    "/blog/dark-mode-tokens",   # 测试文件名
    "/blog/{page",              # 文档里被截断的示例
    "/blog/api/",               # 前端/nginx 转发前缀，不是后端映射
    "/common/upload*",          # 文档里的通配写法
)
ENDPOINT_PATH_CHARS = r"A-Za-z0-9_/{}.$\-*"


def _java_files(ck):
    files = []
    for mod in SUB_MODULES:
        files += ck.walk_files("%s/src/main/java" % mod, {".java"})
    return files


def _join_mapping(base, sub):
    b = "" if base is None else base.rstrip("/")
    s = sub or ""
    if not s:
        return b or "/"
    if not s.startswith("/"):
        s = "/" + s
    return (b + s) if b else s


def _mapping_args(text):
    """解析映射注解括号内的路径字面量"""
    text = text.strip()
    if not text:
        return [""]
    m = re.search(r"(?:value|path)\s*=\s*(\{[^}]*\}|\"[^\"]*\")", text)
    if m:
        vals = re.findall(r"\"([^\"]*)\"", m.group(1))
        return vals or [""]
    m = re.match(r"\s*\{", text)
    if m:
        end = text.find("}")
        chunk = text[: end + 1] if end != -1 else text
        vals = re.findall(r"\"([^\"]*)\"", chunk)
        return vals or [""]
    m = re.match(r"\s*\"([^\"]*)\"", text)
    if m:
        return [m.group(1)]
    return [""]


def _compile_path(p):
    if "*" in p:
        esc = re.escape(p).replace(r"\*\*", "\x00").replace(r"\*", "[^/]*").replace("\x00", ".*")
        return re.compile("^" + esc + "$")
    return None


def collect_backend_endpoints(ck):
    """返回 (exact:set, class_prefixes:set, rooted:set, patterns:list)"""
    exact = set()
    class_prefixes = set()
    rooted = set()
    patterns = []
    for rel in _java_files(ck):
        lines = ck.read_lines(rel)
        class_base = None
        class_annot_idx = None
        for i, line in enumerate(lines):
            am = ANNOT_RX.match(line.strip())
            if am and am.group(1) == "Request":
                class_base = _mapping_args(am.group(2))[0]
                class_annot_idx = i
                break
        if class_base:
            class_prefixes.add(class_base)
        for i, line in enumerate(lines):
            stripped = line.strip()
            am = ANNOT_RX.match(stripped)
            if not am:
                continue
            if i == class_annot_idx:
                continue
            body = am.group(2)
            if body.count("(") > body.count(")"):
                body = body + " " + " ".join(x.strip() for x in lines[i + 1:i + 4])
            for p in _mapping_args(body):
                if p in ("/", ""):
                    continue
                if p.startswith("/"):
                    rooted.add(p)
                full = _join_mapping(class_base, p)
                rx = _compile_path(full)
                if rx:
                    patterns.append(rx)
                else:
                    exact.add(full)
    return exact, class_prefixes, rooted, patterns

def _normalize_endpoint(p):
    p = p.rstrip(".,;:，。；：、)」（")
    p = p.split("?")[0].split("#")[0]
    # 文档里的 `/*`、`/**` 是目录式说明，检查其父路径即可
    while p.endswith("/*"):
        p = p[:-2]
    return p or "/"


def _norm_braces(p):
    p = re.sub(r"\{[^/]*:[^/]*\}", "{}", p)
    return re.sub(r"\{[^/}]+\}", "{}", p)


def _match_endpoint(p, exact, class_prefixes, rooted, patterns, security_cfg):
    cand = _norm_braces(p)
    for e in exact:
        if _norm_braces(e).rstrip("/") == cand.rstrip("/"):
            return True, "exact"
    for rx in patterns:
        if rx.match(p):
            return True, "fallback"
    # 控制器类级前缀（如 /system/page 是 BlogPageController 的 @RequestMapping）
    if cand.rstrip("/") in {x.rstrip("/") for x in class_prefixes}:
        return True, "class-prefix"
    # 方法级根路径（@GetMapping("/sitemap.xml") 这类无类前缀的映射）
    if cand.rstrip("/") in {x.rstrip("/") for x in rooted}:
        return True, "root-mapping"
    # 文档给的通用前缀（如 /blog/**, /system/**、/common/blog/**）：只要存在该前缀下的真实映射即算存在
    base = cand.rstrip("/") + "/"
    if any(x.rstrip("/") == cand.rstrip("/") for x in class_prefixes):
        return True, "class-prefix"
    # 顶层 API 分组（/system/**、/blog/**）：只要该分组下有任意真实映射即算存在
    top = cand.rstrip("/")
    if top.count("/") == 1 and any(x.rstrip("/").startswith(top + "/") for x in class_prefixes):
        return True, "group-prefix"
    if len(base) > 2 and (any(e.rstrip("/").startswith(base) for e in exact)
                          or any(x.rstrip("/").startswith(base) for x in class_prefixes)):
        return True, "prefix"
    if security_cfg and re.search(re.escape(p) + r"(?=[\"'])", security_cfg):
        return True, "security"
    return False, None

def check_endpoints(ck):
    name = "端点"
    exact, class_prefixes, rooted, patterns = collect_backend_endpoints(ck)
    if not exact and not patterns:
        ck.add("P0", "zhi-admin/src/main/java", 1, "后端路由表", "解析为空（脚本失效）", name)
        return
    security_cfg = ck.read_text("zhi-framework/src/main/java/com/zhi/framework/config/SecurityConfig.java") or ""
    rx = re.compile(r"(?<![\w./-])/(?:blog|system|system-stats|statistics|common|auth|manage)(?:/[%s]+)*" % ENDPOINT_PATH_CHARS)
    for rel in DOC_ENDPOINT_FILES:
        lines = ck.read_lines(rel)
        if not lines:
            ck.skip("%s 不存在，跳过端点检查" % rel)
            continue
        for i, line in enumerate(lines, start=1):
            for m in rx.finditer(line):
                raw = _normalize_endpoint(m.group(0))
                if len(raw) <= 1:
                    continue
                if any(raw.startswith(p) for p in NON_ENDPOINT_PREFIXES):
                    continue
                if any(raw == p or raw.startswith(p + "/") for p in SPECIAL_PATH_PREFIXES):
                    continue
                if any(x in line for x in REMOVED_PATHS):
                    continue
                # SecurityConfig 的「路径白名单/鉴权规则」不是控制器端点：`/system/**` 这类分组说明只校验前缀下有映射
                if "**" in raw and re.search(r"SecurityConfig|anonymous|Anonymous|JWT|permitAll|PreAuthorize", line):
                    continue
                if re.search(r"\.(ts|vue|java|xml|yml|yaml|json|md|sql|js|scss|css)$", raw):
                    continue
                if "/src/" in raw or raw.endswith(".test"):
                    continue
                ok, _how = _match_endpoint(raw, exact, class_prefixes, rooted, patterns, security_cfg)
                if not ok:
                    ck.add("P1", rel, i, "文档声明后端端点 %s" % raw,
                           "Java 控制器 @RequestMapping+@GetMapping/@PostMapping 拼装无匹配", name)

    # 反向：README 里仍把已下线的 /system/image/* 挂"图片处理"能力
    for ln, line in ck.grep("README.md", r"/system/image"):
        ok, _how = _match_endpoint("/system/image", exact, class_prefixes, rooted, patterns, security_cfg)
        if not ok:
            ck.add("P1", "README.md", ln, "声称提供图片处理接口 /system/image/*",
                   "SysImageController 已在 d9108367 删除，仓库内无任何 /system/image 映射（前端也无调用）", name)

    for rel, path, label in [("AGENTS.md", "/blog/auth/login", "声称已移除的 `/blog/auth/login`")]:
        for ln, line in ck.grep(rel, r"legacy .*gone|已移除"):
            if path in line:
                ok, _how = _match_endpoint(path, exact, class_prefixes, rooted, patterns, security_cfg)
                if ok:
                    ck.add("P1", rel, ln, label, "但 Java 控制器里仍然存在", name)
                break

# ==========================================================================
# 3. 功能开关（blog_setting）
# ==========================================================================
SEED_FILE = "sql/00_init_database.sql"
SEED_ROW_RX = re.compile(r"^\s*\(\s*'([a-z][a-z0-9_]{2,})'\s*,")


def sql_seeded_keys(ck):
    keys = {}
    in_insert = False
    for i, line in enumerate(ck.read_lines(SEED_FILE), start=1):
        if re.search(r"INSERT\s+(IGNORE\s+)?INTO\s+`?blog_setting`?", line, re.I):
            in_insert = True
            continue
        if in_insert:
            if re.match(r"^\s*\)", line):
                in_insert = False
                continue
            m = SEED_ROW_RX.match(line)
            if m:
                keys.setdefault(m.group(1), i)
    return keys


def switch_keys_from_docs(ck):
    """从 AGENTS.md / CLAUDE.md 抽取「博客功能开关」键名 -> (file, line)

    只认「正文里成串出现、且以 _enabled/_review 结尾」的行；AGENTS.md 里那些
    只包一个键的反引号（如 `view_count_enabled` 段末）也一并算作文档声明。
    """
    out = {}
    for rel in ["AGENTS.md", "CLAUDE.md"]:
        for i, line in enumerate(ck.read_lines(rel), start=1):
            keys = [m.group(1) for m in re.finditer(r"`([a-z][a-z0-9_]*_(?:enabled|review))`", line)]
            if "Blog Feature Toggles" in line or "Server-side enforcement" in line or len(keys) >= 2:
                for k in keys:
                    out.setdefault(k, (rel, i))
    return out

def switch_keys_from_agents_extended(ck):
    """AGENTS.md 里其它以反引号出现的 *_enabled / *_review 键：被文档当作生效开关描述"""
    out = {}
    for rel in ["AGENTS.md", "CLAUDE.md"]:
        for i, line in enumerate(ck.read_lines(rel), start=1):
            for m in re.finditer(r"`([a-z][a-z0-9_]*_(?:enabled|review))`", line):
                out.setdefault(m.group(1), (rel, i))
    return out

def check_switches(ck):
    name = "功能开关"
    seeds = sql_seeded_keys(ck)
    doc_keys = switch_keys_from_docs(ck)
    if not doc_keys:
        ck.add("P1", "AGENTS.md", 1, "功能开关键列表", "文档中未解析到任何开关（格式变动？）", name)
        return

    java_text = {f: (ck.read_text(f) or "") for f in _java_files(ck)}
    ui_text = {}
    for f in ck.walk_files("zhi-ui/src", {".ts", ".vue"}):
        if f.endswith(".test.ts") or f.endswith(".spec.ts"):
            continue
        ui_text[f] = ck.read_text(f) or ""

    # 只做「白名单透传 / 兜底默认值」的类，不算开关被实际使用
    passthrough = {"BlogFrontSettingController.java", "BlogFrontController.java"}

    extended = switch_keys_from_agents_extended(ck)
    for key, (rel, ln) in sorted(extended.items()):
        if key in doc_keys:
            continue
        java_any = [f for f, t in java_text.items() if re.search(r'"' + re.escape(key) + r'"', t)]
        ui_any = [f for f, t in ui_text.items() if re.search(r"['\"]" + re.escape(key) + r"['\"]", t)]
        if key not in seeds:
            tag = "文档声明" if (java_any or ui_any) else "文档提到"
            ck.add("P1" if (java_any or ui_any) else "P2", rel, ln,
                   tag + " blog_setting 键 `" + key + "`", "sql/00_init_database.sql 的 blog_setting 种子里不存在", name)
        elif not java_any and not ui_any:
            ck.add("P2", rel, ln, "文档提到 blog_setting 键 `" + key + "`",
                   "SQL 有种子，但代码中无任何读取", name)

    for key, (rel, ln) in sorted(doc_keys.items()):
        if key not in seeds:
            ck.add("P1", rel, ln, "开关 `%s`" % key,
                   "sql/00_init_database.sql 的 blog_setting 种子里不存在", name)
        java_use = []
        for f, text in java_text.items():
            if re.search(r"\"%s\"" % re.escape(key), text) and os.path.basename(f) not in passthrough:
                java_use.append(f)
        ui_use = [f for f, t in ui_text.items()
                  if re.search(r"['\"]%s['\"]" % re.escape(key), t)
                  and not f.endswith("views/admin/blog/setting/index.vue")]
        if not java_use and not ui_use:
            ck.add("P2", rel, ln, "开关 `%s` 声明为生效" % key,
                   "代码中无实际读取（仅出现在设置页/白名单）", name)
        elif not java_use:
            ck.add("P3", rel, ln, "开关 `%s`" % key,
                   "后端不强制，仅前端 %s 读取" % os.path.basename(ui_use[0]), name)
        elif not ui_use:
            ck.add("P3", rel, ln, "开关 `%s`" % key,
                   "仅后端读取（%s），前端无消费" % os.path.basename(java_use[0]), name)

    code_keys = {}
    for f, t in ui_text.items():
        for m in re.finditer(r"isFeatureEnabled\(\s*['\"]([a-z][a-z0-9_]+)['\"]", t):
            code_keys.setdefault(m.group(1), f)
    for f, t in java_text.items():
        for m in re.finditer(r'selectSettingValueByKey\(\s*"([a-z][a-z0-9_]+)"', t):
            code_keys.setdefault(m.group(1), f)
    for key, f in sorted(code_keys.items()):
        if key not in seeds:
            ck.add("P1", f, 1, "代码读取 blog_setting.`%s`" % key,
                   "sql/00_init_database.sql 种子里没有该键", name)


# ==========================================================================
# 4. 目录结构
# ==========================================================================
def check_structure(ck):
    name = "目录结构"
    lines = ck.read_lines("README.md")
    start = None
    for i, line in enumerate(lines, start=1):
        if "项目结构" in line and line.lstrip().startswith("#"):
            start = i
            break
    if start is None:
        ck.add("P2", "README.md", 1, "「项目结构」小节", "未找到", name)
        return
    in_block = False
    checked = 0
    for i in range(start - 1, len(lines)):
        line = lines[i]
        if line.strip().startswith("```"):
            if not in_block:
                in_block = True
                continue
            break
        if not in_block:
            continue
        m = re.search(r"[├└│]\S*\s+([A-Za-z0-9_.\-/]+)", line)
        if not m:
            continue
        entry = m.group(1).rstrip("/")
        if entry in ("ZhiBlog", "ZhiBlog/"):
            continue
        checked += 1
        if not ck.exists(entry):
            ck.add("P1", "README.md", i + 1, "结构项 `%s`" % entry, "仓库中不存在", name)
        for sub in re.findall(r"src/[A-Za-z0-9_./-]+", line):
            sub = sub.rstrip("/.,")
            if not ck.exists(os.path.join(entry, sub)) and not ck.exists(sub):
                ck.add("P3", "README.md", i + 1, "结构项注释里的 `%s`" % sub,
                       "既不在 %s/ 也不在仓库根" % entry, name)
    if checked == 0:
        ck.add("P2", "README.md", start, "「项目结构」代码块", "未解析到任何目录项", name)

# ==========================================================================
# 5. 环境变量
# ==========================================================================
ENV_EXAMPLE = ".env.example"

# property_key -> 提供该属性的配置文件（Spring Boot 宽松绑定：SERVER_PORT 覆盖 server.port）
ENV_ALIAS_SOURCES = {}

RUNTIME_INJECTED = {
    # 容器/基础镜像运行时变量
    "TZ", "LANG", "LC_ALL", "DOCKER", "PATH", "HOME", "PWD", "USER", "SHELL", "TERM",
    "JAVA_HOME", "MAVEN_HOME", "JAVA_OPTS", "NODE_ENV",
    # CI / 流水线平台
    "CI", "GITHUB_REF_NAME", "GITHUB_REF", "GITHUB_REF_TYPE", "GITHUB_SHA", "GITHUB_TOKEN",
    "GITHUB_ENV", "GITHUB_OUTPUT", "GITHUB_STEP_SUMMARY", "GITHUB_REPOSITORY",
    "GITEE_BRANCH", "GITEE_PARAMS", "TAG_NAME", "POM_VERSION", "OLD", "NEW",
    # 本脚本自身
    "DOC_CHECK_ROOT", "NO_COLOR", "VERIFY_UPGRADE", "MYSQL_ROOT_PASSWORD", "MYSQL_PASSWORD",
    "MYSQL_HOST", "MYSQL_PORT", "MYSQL_USER", "MYSQL_DATABASE",
}


def env_example_vars(ck):
    out = {}
    for i, line in enumerate(ck.read_lines(ENV_EXAMPLE), start=1):
        if line.lstrip().startswith("#"):
            continue
        m = re.match(r"^([A-Z][A-Z0-9_]*)\s*=", line)
        if m:
            out.setdefault(m.group(1), i)
    return out


def _yaml_leaf_keys(text):
    """按缩进还原 YAML 全路径：[(父级栈, 最终键名)]"""
    out = []
    stack = []
    for raw in text.splitlines():
        line = raw.split("#", 1)[0].rstrip()
        if not line.strip():
            continue
        m = re.match(r"^(\s*)(-\s+)?([A-Za-z0-9_.-]+)\s*:(\s*(.*))?$", line)
        if not m:
            continue
        indent = len(m.group(1))
        key = m.group(3)
        value = (m.group(5) or "").strip()
        while stack and stack[-1][0] >= indent:
            stack.pop()
        path = [k for _, k in stack] + [key]
        out.append((path[:-1], key))
        if value == "":
            stack.append((indent, key))
    return out


def relaxed_env_aliases(property_key):
    """Spring Boot 宽松绑定：security.validation.enabled 可由 SECURITY_VALIDATION_ENABLED 提供"""
    return property_key.replace(".", "_").replace("-", "_").upper()


def env_consumers(ck):
    consumers = {}

    def note(var, rel):
        consumers.setdefault(var, set()).add(rel)

    for mod in SUB_MODULES:
        for rel in ck.walk_files("%s/src/main/resources" % mod, {".yml", ".yaml", ".properties"}):
            text = ck.read_text(rel) or ""
            for m in re.finditer(r"\$\{([A-Z][A-Z0-9_]{2,})(?::[^}]*)?\}", text):
                note(m.group(1), rel)
            property_keys = {".".join(stack + [key]) for stack, key in _yaml_leaf_keys(text)}
            # 只有「叶子属性」（值不是嵌套映射）才可能被环境变量覆盖；
            # 中间节点（blog、email-code ...）整组无法用环境变量覆盖，单独记录后忽略
            for stack, key in _yaml_leaf_keys(text):
                if not stack:
                    continue
                alias = relaxed_env_aliases(".".join(stack + [key]))
                ENV_ALIAS_SOURCES[alias] = rel
                note(alias, rel)
        for rel in ck.walk_files("%s/src/main/java" % mod, {".java"}):
            text = ck.read_text(rel) or ""
            for m in re.finditer(r"\$\{[A-Za-z0-9_.\-]+:\$\{([A-Z][A-Z0-9_]{2,})", text):
                note(m.group(1), rel)
            for m in re.finditer(r'System\.getenv\(\s*"([A-Z][A-Z0-9_]{2,})"', text):
                note(m.group(1), rel)

    # 配置里已用 ${VAR:default} 显式声明过的变量：无需再写进 .env.example
    placeholders = set()
    for mod in SUB_MODULES:
        for rel in ck.walk_files("%s/src/main/resources" % mod, {".yml", ".yaml", ".properties"}):
            text = ck.read_text(rel) or ""
            placeholders.update(mm.group(1) for mm in re.finditer(r"\$\{([A-Z][A-Z0-9_]{2,})(?::[^}]*)?\}", text))
    # Java 里 @Value("...:${VAR:}") 的兜底变量在上面的 consumers 里已能被识别
    for rel in ck.walk_files(".", {".yml", ".yaml"}):
        base = os.path.basename(rel)
        if not (base.startswith("docker-compose") or rel.endswith("ReleasePipeline.yml")):
            continue
        text = ck.read_text(rel) or ""
        for m in re.finditer(r"(?:\$|\$\$)\{([A-Z][A-Z0-9_]{2,})(?::[^}]*)?\}", text):
            if rel.endswith("ReleasePipeline.yml"):
                continue
            note(m.group(1), rel)

    for rel in ck.walk_files("zhi-ui", {".ts", ".js", ".vue"}):
        text = ck.read_text(rel) or ""
        for m in re.finditer(r"import\.meta\.env\??\.([A-Z][A-Z0-9_]{2,})", text):
            note(m.group(1), rel)

    shell_declared = {}
    for rel in ck.walk_files("scripts", {".sh"}) + ck.walk_files(".", {".sh"}):
        text = ck.read_text(rel) or ""
        for m in re.finditer(r"^\s*(?:local\s+|export\s+|readonly\s+)?([A-Z][A-Z0-9_]*)\s*=", text, re.M):
            shell_declared.setdefault(m.group(1), rel)
        # 真正的外部输入写法：${VAR:-default} / ${VAR:?msg}
        for m in re.finditer(r"\$\{([A-Z][A-Z0-9_]{2,}):[-?]", text):
            note(m.group(1), rel)
    for var, rel in shell_declared.items():
        if var in consumers and consumers[var] == {rel}:
            del consumers[var]
    return consumers, placeholders


ENV_DOC_FILES = ["README.md", "AGENTS.md", "CLAUDE.md",
                 "docs/DEPLOYMENT_RELEASE.md", "docs/SECURITY_CONFIG.md", "docs/SECURITY_HARDENING.md"]
ENV_WORDS = {"ENV", "JSON", "JWT", "SMTP", "HTTPS", "HTTP", "SQL", "URL", "API", "DOM", "XSS", "IP", "OK",
             "MODE", "DEV", "PROD", "SSR", "NODE", "BASE_URL"}


def check_env(ck):
    name = "环境变量"
    declared = env_example_vars(ck)
    consumers, placeholders = env_consumers(ck)
    if not declared:
        ck.add("P1", ENV_EXAMPLE, 1, ".env.example", "不存在或未解析到变量", name)
        return

    for var, ln in sorted(declared.items(), key=lambda kv: kv[1]):
        owners = consumers.get(var, set())
        aliased = ENV_ALIAS_SOURCES.get(var)
        # 只作为 yml 中间/叶子属性出现、且不是框架前缀：属于配置属性而非环境变量
        if aliased and not var.startswith(("SPRING_", "SERVER_", "LOGGING_", "MANAGEMENT_", "TOKEN_")):
            continue
        if not owners:
            if var in RUNTIME_INJECTED:
                continue
            ck.add("P2", ENV_EXAMPLE, ln, "声明变量 `%s`" % var,
                   "application*.yml / @Value / docker-compose / 前端代码 中均未引用", name)
            continue
        if aliased and var not in placeholders:
            # 只在 yml 里以「同名属性」形式存在：属于 Spring 宽松绑定覆盖点，不是显式占位
            ck.add("P3", ENV_EXAMPLE, ln, "声明变量 " + chr(96) + var + chr(96),
                   "yml 中没有显式的 " + "${" + var + ":...}" + " 占位，只覆盖 " + aliased
                   + " 的同名属性（宿主/CI/compose 注入时生效）", name)
            continue

    for var, owners in sorted(consumers.items()):
        if var in declared or var in RUNTIME_INJECTED or var in placeholders:
            continue
        # 只以 yml 属性形式出现、且非框架前缀：是配置项而不是环境变量
        if var in ENV_ALIAS_SOURCES:
            continue
        # 前端 import.meta.env.X 只读 Vite 注入量：VITE_* 由构建期决定，非 VITE_* 永远读不到
        if all(f.startswith("zhi-ui/") for f in owners):
            if var.startswith("VITE_"):
                ck.add("P2", ENV_EXAMPLE, 1, "前端引用构建期变量 " + "${" + var + "}" ,
                       ".env.example 未声明（VITE_* 需由构建环境提供）", name)
            continue
        # 只被「父级属性」命中（如 BLOG -> blog.xxx）：环境变量无法覆盖整个映射，忽略
        if not any("/src/main/resources/" not in f for f in owners) and not var.startswith(("SPRING_", "SERVER_", "LOGGING_", "MANAGEMENT_", "TOKEN_")):
            continue
        rels = sorted(owners)
        ck.add("P2", rels[0], 1, "代码引用 `${%s}`" % var,
               ".env.example 未声明（引用处：%s）" % ", ".join(rels[:3]), name)

    for rel in ENV_DOC_FILES:
        for i, line in enumerate(ck.read_lines(rel), start=1):
            if not re.search(r"\.env|环境变量|变量|Env ", line):
                continue
            for m in re.finditer(r"`([A-Z][A-Z0-9_]{3,})`", line):
                var = m.group(1)
                if var in ENV_WORDS or var in declared or var in RUNTIME_INJECTED:
                    continue
                if var.startswith("VITE_"):
                    ck.add("P3", rel, i, "文档提到构建期变量 `%s`" % var,
                           ".env.example 里只有注释占位（VITE_* 是构建期变量，运行时 .env 无效）", name)
                    continue
                ck.add("P2", rel, i, "文档要求设置 `%s`" % var, ".env.example 未声明", name)

# ==========================================================================
# 附加：文档里点名的仓库文件必须真实存在
# ==========================================================================
PATH_DOC_FILES = ["README.md", "AGENTS.md", "CLAUDE.md",
                  "docs/VERSION_MANAGEMENT.md", "docs/DEPLOYMENT_RELEASE.md"]
# 反引号里出现、但属于「不要求存在于本仓库」的东西
PATH_IGNORE_PARTS = ("...", "*", "/", ".example.", "~")
PATH_SUFFIXES = (".md", ".yml", ".yaml", ".sh", ".sql", ".xml", ".json", ".conf", ".java", ".ts", ".vue", ".html")
# 例子/占位符文件名
PATH_PLACEHOLDERS = {"vX.Y.Z.md", "my-file.md", "X.vue"}
_BASENAME_INDEX = {}


def _basename_exists(ck, basename):
    if "index" not in _BASENAME_INDEX:
        index = set()
        for dirpath, dirnames, filenames in os.walk(ROOT):
            dirnames[:] = [d for d in dirnames if d not in GLOBAL_IGNORE_DIRS]
            for f in filenames:
                index.add(f)
        _BASENAME_INDEX["index"] = index
    return basename in _BASENAME_INDEX["index"]


def check_doc_paths(ck):
    name = "文档路径"
    findings = []
    rx = re.compile(r"`([A-Za-z0-9_][A-Za-z0-9_./\-]*\.(?:md|yml|yaml|sh|sql|xml|json|conf|java|ts|vue|html))`")
    already_reported = set()
    for rel in PATH_DOC_FILES:
        base_dir = os.path.dirname(rel)
        for i, line in enumerate(ck.read_lines(rel), start=1):
            for m in rx.finditer(line):
                p = m.group(1)
                if any(x in p for x in PATH_IGNORE_PARTS) or p in PATH_PLACEHOLDERS:
                    continue
                if not p.endswith(PATH_SUFFIXES):
                    continue
                candidates = [p, os.path.join(base_dir, p), os.path.join("docs", p)]
                if any(ck.exists(c) for c in candidates):
                    continue
                # 文档常只写文件名（如 application.yml / BlogLayout.vue），按文件名到仓库里找
                if _basename_exists(ck, os.path.basename(p)):
                    continue
                base = os.path.basename(p)
                if base in already_reported:
                    continue
                already_reported.add(base)
                findings.append(("P2", rel, str(i), "文档点名文件 `%s`" % p, "仓库中不存在", name))
    return findings


# ==========================================================================
# 输出
# ==========================================================================
SEVERITY_ORDER = {"P0": 0, "P1": 1, "P2": 2, "P3": 3}


def run():
    ck = Checker()
    for fn in (check_versions, check_endpoints, check_switches, check_structure, check_env):
        try:
            fn(ck)
        except Exception as exc:
            ck.add("P0", "scripts/check-doc-consistency.sh", 0, "检查项 %s 崩溃" % fn.__name__,
                   "%s: %s" % (type(exc).__name__, exc), fn.__name__)

    path_findings = check_doc_paths(ck)
    for pf in path_findings:
        ck.results.append(pf)
    results = sorted(ck.results, key=lambda r: (SEVERITY_ORDER.get(r[0], 9), r[5], r[1], int(r[2] or 0)))
    if results:
        print("== 不一致清单 ==")
        for sev, file, line, doc, actual, check in results:
            print("[%s][%s] %s:%s  %s  →  实际: %s" % (sev, check, file, line, doc, actual))
        print("")
    for reason in ck.skipped:
        print("[skip] %s" % reason)

    counts = {}
    by_check = {}
    for sev, _f, _l, _d, _a, check in results:
        counts[sev] = counts.get(sev, 0) + 1
        by_check[check] = by_check.get(check, 0) + 1
    print("== 汇总 ==")
    print("  P0(阻断/必错): %d" % counts.get("P0", 0))
    print("  P1(不一致):    %d" % counts.get("P1", 0))
    print("  P2(可疑):      %d" % counts.get("P2", 0))
    print("  P3(提示):      %d" % counts.get("P3", 0))
    print("  合计:          %d" % len(results))
    if by_check:
        print("  按类别: " + ", ".join("%s=%d" % kv for kv in sorted(by_check.items(), key=lambda kv: -kv[1])))

    print("")
    print("  说明: P0=阻断/必错  P1=文档与代码不一致  P2=可疑（需人工判定）  P3=提示（通常无需修改）")
    print("  口径: 仅出现在配置 ${VAR:default} 占位里的变量不需要写进 .env.example；")
    print("        Spring 宽松绑定变量（SERVER_PORT / LOGGING_LEVEL_ROOT ...）会覆盖 yml 属性，")
    print("        但 .env 里的同名项能否被读到取决于 Spring Boot 对 spring.config.import 扩展名的处理。")
    return 0 if not (results or path_findings) else 1


if __name__ == "__main__":
    if not os.path.isfile(os.path.join(ROOT, "pom.xml")):
        sys.stderr.write("未在 %s 找到 pom.xml，请在仓库根目录运行\n" % ROOT)
        sys.exit(2)
    sys.exit(run())