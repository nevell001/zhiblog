# CLAUDE.md

ZhiBlog（知博）：Spring Boot 3.5.16 + Vue 3 + Element Plus + TypeScript 的 RuoYi-Vue 3.9.1 衍生博客系统（Jakarta EE / Java 17）。**项目约定、命令、安全约束以 `AGENTS.md` 为准，本文件只补充 Claude Code 侧的差异。**

## 与 AGENTS.md 的差异

- 前端脚本：`npm run lint`（自动修复）、`npm run format`（自动格式化），对应 AGENTS.md 里的 `lint:check` / `format:check`。
- `mvn test jacoco:report` 生成覆盖率 HTML 报告；后端门槛与统计口径见 `AGENTS.md` 的「测试」一节。

## 品牌

品牌名 "ZhiBlog - 知博"；Mo-Blog 应用主题已移除，`--mo-*` 仅作为沿用的设计令牌前缀保留。包结构用 `com.zhi.*`。用户可见文案里不要出现「若依」或「墨 Blog」。

## 代码结构补充

- 后台管理页面 `views/admin` 按权限动态加载，路由来自后端菜单，不在前端硬编码。
- 主类仍是 `com.zhi.RuoYiApplication`（v1.3.5 从 `ruoyi-*` 改名为 `zhi-*` 时保留的兼容名）。
- 评论状态：`0` 待审核 / `1` 已发布 / `2` 已删除（驳回复用 `2`）。
- 站内通知写 `blog_notification`：回复通知父评论作者，顶层评论通知文章作者，自我通知跳过。
- 文章搜索主路径是 `MATCH(title, content) AGAINST(...)`（依赖 `ft_article_title_content`），`BlogArticleServiceImpl` 捕获 `UncategorizedSQLException` 后退化为 LIKE。

## 参考

`AGENTS.md`、`docs/VERSION_MANAGEMENT.md`、`docs/SECURITY_CONFIG.md`、`docs/adr/`。
