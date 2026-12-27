# AGENTS.md

ZhiBlog：Spring Boot 3.5.16（Java 17，`jakarta.*`，Spring Security 6）+ Vue 3 + TypeScript 的 RuoYi-Vue 3.9.1 衍生博客系统。需要 MySQL 8.4+ 和 Redis 6.2+。版本号以根 `pom.xml` 为准。

## 命令

后端（仓库根）：`mvn clean install -DskipTests`、`mvn test -Dtest=ClassName`、`mvn test -pl zhi-system`、`mvn checkstyle:check`。启动：`cd zhi-admin && mvn spring-boot:run`。
前端（`zhi-ui`）：`npm run dev`、`npm run test`、`npm run test:coverage`、`npm run lint:check`、`npm run format:check`、`npm run build:prod`。
Docker：`docker compose -f docker-compose.dev.yml up -d`（无默认 compose，必须显式指定 dev/prod）。
数据库：`mysql -u root -p zhiblog < sql/00_init_database.sql`。

`.env` 由 `application.yml` 的 `spring.config.import`（`optional:file:./.env[.properties]` + `../.env` 兜底）加载，改完要重启后端。
**`./` 相对进程工作目录**：从仓库根启动读根 `.env`，从 `zhi-admin/` 启动靠 `../` 兜底；`[.properties]` 后缀提示不能删，否则无扩展名文件不被解析。行为由 `DotEnvImportTest` 钉住。
**`.env` 按 properties 原样解析，不做宽松绑定**：`SPRING_PROFILES_ACTIVE` / `LOGGING_LEVEL_ROOT` / `SECURITY_VALIDATION_ENABLED` 这类大写名只有被 `source .env` 或 docker compose `env_file` 注入成真正的环境变量才生效；只靠 `spring.config.import` 读到的键名是大写的，`server.port`、`logging.level.root` 这类属性绑不上。

## 架构

Controller → Service → Mapper（MyBatis）。

- `zhi-admin`：启动模块（`com.zhi.RuoYiApplication`，8080），另有前台公开接口 `com.zhi.web.controller.blog` / `com.zhi.web.controller.auth`。
- `zhi-system`：业务逻辑，10 个后台 `Blog*Controller`（`com.zhi.system.controller`）与 Mapper XML（`zhi-system/src/main/resources/mapper/system/`）。
- `zhi-framework`：Security/JWT、拦截器、AOP、Redis/Druid 配置。
- `zhi-common`：工具、常量、基类、XSS 过滤器。
- `zhi-ui`：`views/blog`（前台）、`views/admin`、`api`、`stores`。

## 认证与用户类型

- 唯一登录入口 `POST /auth/login`（`zhi-admin/.../controller/auth/`）；`GET /auth/user/info`；`BlogAuthController`（`/blog/auth/*`）只管注册、邮箱验证码、重置密码。登出走 Spring Security 的 `POST /logout`。
- 注册开关是 `sys_config.sys.account.registerUser`，**默认关闭**，且只认字面量 `"true"`。不要改走 `BlogSwitchUtils`（那套默认开启、规则相反）。后台「用户注册」卡片是例外，读 `GET /system/setting/registration`、写 `updateByKey`（带 `sys_config` 镜像与缓存驱逐）。直接用 SQL 改会让 Redis 缓存变脏。
- `sys_user.user_type`（`00` 系统用户 / `01` 博客用户）决定前端是否显示后台入口，由 `RegisterUserTypePolicyTest` 守。老库需跑 `sql/99_fix_blog_user_type_v1.4.3.sql`，跑完要重新登录。

## 功能开关

开关口径由两个测试固定：后端 `SwitchRulePolicyTest`（禁止手写 `equals("true")`，只放行注册键）、前端 `featureSwitch.test.ts`。判定规则只有 `false`/`"false"`/`"0"`/`0` 是关闭，其余（含缺行）都是开启。服务端强制生效：`comment_enabled`、`search_enabled`、`view_count_enabled`、`comment_review`、`email_notify_enabled`、`referer_enabled`；仅前端消费：`share_enabled`、`sidebar_enabled`、`footer_enabled`、`copyright_enabled`。


## 安全与运维约束

- `SecurityConfigValidator` 启动校验：prod 缺 `R_TOKEN_SECRET`（≥64 字符）、`DRUID_PASSWORD`、`REDIS_PASSWORD`、`DB_PASSWORD` 会**阻断启动**，dev 仅告警。仅 dev 可用 `SECURITY_VALIDATION_ENABLED=false` 绕过。
- Druid 口令读取 `spring.datasource.druid.stat-view-servlet.login-password` 并回落到 `DRUID_PASSWORD`；Druid 控制台本身不配置，数据库监控走 Actuator。
- `/error` 必须保持 `permitAll`：`RefererFilter` 的 `sendError()` 会触发 ERROR dispatch，若 `/error` 需要认证，RuoYi 的未认证处理器会把 `403` 改写成 `HTTP 200 + code 401`。
- 客户端 IP 只在**直连对端是可信代理**（回环或私网）时才取 `X-Real-IP`/`X-Forwarded-For`，且用最右侧合法跳。nginx 必须**覆盖**而非追加（`proxy_set_header X-Forwarded-For $remote_addr`），Vite 代理需 `xfwd: true`；否则限流和 24h 阅读去重都建立在调用方可控的值上。
- 防盗链比对 **host**：空 Referer 与同源始终放行，白名单条目精确匹配或作为 referer host 的父域（忽略端口/协议/路径/大小写）。不要退回 `referer.contains(domain)`。
- 媒体库删除前先查引用（文章/页面正文、`blog_setting`、友链 logo、用户头像），被引用则抛 `ServiceException`；`BlogMediaController` 把被拒项聚合成 `warn`(601)。不要改成先删物理文件。
- 回收站是软删除（`del_flag='1'`，`update_time` 即回收时间）。后台列表/导出的 mapper 必须保留 `<choose><otherwise>del_flag=0</otherwise></choose>` 默认分支；恢复时遇到同名存活文章要拒绝（`warn` 601）并保留 `blog_article_tag`；彻底删除只匹配 `del_flag='1'`。`RecycleBinCleanupTask` 每日 01:20 清理 30 天前的回收项。
- PV/UV：`blog_visit_log` 每次浏览一行，当天首次由 Redis `blog:visit:day:<date>:<type>:<id>:<visitorKey>`（48h）标记 `is_unique='1'`。保留 90 天，`DailyStatsSyncTask` 每日 01:10 清理。口径差异是有意的：`blog_article.view_count` 按 24h 去重，日 PV 计每次访问、UV 计当日独立访客。
- Actuator 是唯一内置监控：`health`/`info` 匿名供探活，根链接/metrics/env/configprops 需 `monitor:actuator:list`。入口由 `zhi-ui/src/utils/monitorUrl.ts` 解析：博客设置 `actuator_url` → 构建期 `VITE_ACTUATOR_URL` → 同源 `/manage/actuator`。不要在页面里硬编码 `localhost:8080`；SPA 读不到容器运行时变量。`import.meta.env.VUE_APP_ENV` 永远不存在，用 `PROD`/`MODE`。
- 上传落盘 `./uploadPath/`。Vite 代理（仅开发）：`/dev-api/*`（去前缀）、`^/blog/api/` → `/blog`、`/profile/` → 上传目录、`/manage/*` → Actuator；`DOCKER=true` 时启用轮询监听。生产 nginx **不得**反代 `/dev-api/`（生产构建走 `/api`），`nginx.config.test.ts` 守着。

## 版本管理

版本相关校验由 `scripts/check-doc-consistency.sh` 与 CI `docs` job 执行，无需手动跑。

## 前端约定

- 只写 TypeScript；`vite/plugins/*.js` 保持 JS，不要迁移。
- 读 `import.meta.env` 用可选链：`import.meta.env?.VAR || 'default'`。
- API 模块放 `zhi-ui/src/api/`，统一走 `request`，类型放 `src/types/api.d.ts`。
- HMR 失效时用 `npm run dev -- --force`。Docker 内（`DOCKER=true`）绑定挂载收不到 inotify，必须用轮询，否则改动看不出效果。
- **暗色令牌是「重映射」而非保留**：在 `.blog-layout` 内，`--mo-n0/n50/n800/n900` 变成背景色，`--mo-n100/n200/n600` 是主文字色，`--mo-n300/n400/n500` 次要文字，`--mo-p300/p500` 是强调色；`--mo-p600~p900` **不重映射**。所以把 n50/n0/n800/n900 或 p600~p900 用作 `color` 会不可见。admin 区域除自身 scoped 块外没有 remap，必须用 `--el-*`。浅色模式下 `--mo-n300/n400/p200/p300` 是淡色，用作文字只有 1.49~2.52:1。真实渲染要用无头浏览器验证，不能只读调色板。
- 主色填充控件需要配对前景色 `--mo-on-primary`（`utils/theme.ts` 的 `readableOnPrimary` 按对比度选），否则白字只有 1.77~2.78:1。
- 主题色 `theme_color` 的唯一来源是 `blog_setting`（`/common/blog/setting` 公开带出，匿名可见）；`handleThemeStyle()` → `applyMoBlogPalette()` 用它生成 `--mo-p50~p900` 与三个深色覆写（`--mo-p*-dark`），选中色即 `--mo-p600`。默认竹青返回 null 保留手调 Teal 阶。过浅的主色先自动压暗到白底 ≥4.5:1 再派生。不要再从 `sys_config.theme_color` 读（SQL 会删掉那份副本；`updateByKey` 也不再镜像它）。

## 测试

- `scripts/verify-sql.sh` 跑「全新建库两次」，`VERIFY_UPGRADE=1` 再跑 v1.5.0 → 当前升级；CI 的 `sql` job 执行它。改表/菜单/设置清理时同步更新。
- `npm run audit` 固定 registry（本机默认 npmmirror 不实现 security 端点）。Dependabot 覆盖 maven/npm/github-actions，**只在 GitHub 生效**；Gitee 侧没有等价告警。根 `<repositories>` 不能放认证仓库。

## Git

Conventional commits：`feat:`/`fix:`/`docs:`/`style:`/`refactor:`/`test:`/`chore:`，常带 scope。

提交前闸门在 `.githooks/pre-commit`，需每人执行一次 `git config core.hooksPath .githooks` 启用；它只跑 ESLint、Prettier 和文档一致性，`--no-verify` 可跳过。

## 其他文档

- 发版 / 改版本号 → `docs/VERSION_MANAGEMENT.md`
- 改鉴权、安全配置、环境变量校验 → `docs/SECURITY_CONFIG.md`
- 部署加固、密钥轮换、分支保护 → `docs/SECURITY_HARDENING.md`
- 想知道某个设计为什么是这样（字体分层、分类计数口径、目录按需显示…）→ `docs/adr/`
- 改了 README/AGENTS/CLAUDE 或代码里的端点、开关、版本 → 跑 `bash scripts/check-doc-consistency.sh`（CI 与 pre-commit 已接 `--strict`）