# ZhiBlog - 知博

现代化的前后端分离博客系统：Spring Boot 3.5.16 + Vue 3 + Element Plus + TypeScript。

## 🚀 项目特色

- **内容创作**：富文本（Quill）与 Markdown 双编辑器，支持定时发布与自定义页面
- **读者互动**：评论（游客/登录 + 审核）、站内通知 + 邮件通知
- **SEO 友好**：动态 title/description/keywords/canonical、`/sitemap.xml`、`/robots.txt`
- **统计完善**：按访客去重的浏览量、每日 PV/UV 聚合、访问明细（可筛选/导出/清理）
- **安全**：JWT + 图形验证码 + 邮箱码防爆破、IP 限流、XSS 消毒、防盗链白名单后台化
- **权限与开关**：Spring Security 细粒度权限；博客功能开关前台隐藏入口且接口拒绝
- **一键部署**：Docker Compose 管理前后端、MySQL 与 Redis

## 📦 最近更新 (v1.6.2)

本版以工程基建为主，把一批「只写在文档里」的约定改成了可执行的测试，并修掉审查中暴露的真实缺陷。

- 博主头像：首页侧边栏新增「关于博主」卡片，页脚品牌位改为博主头像；换头像后前台立即生效
- 错误响应：`sendError()` 触发的防盗链 403、静态资源 404 恢复真实 HTTP 状态码
- 安全：客户端 IP 判定补齐 IPv6；生产 nginx 删除开发用的 `/dev-api/` 反代
- 工程：新增 7 个源码级契约测试、文档一致性脚本与 pre-commit 钩子

详细变更见 [v1.6.2 发布说明](docs/releases/v1.6.2.md)。

## 🌐 访问方式

| 入口 | 地址 |
| --- | --- |
| 博客前台 | http://localhost:3000/blog |
| 管理后台 | http://localhost:3000/admin |

默认账号 `admin`（首次登录请修改默认密码）。

## 🚀 快速开始

### 环境要求

- Java 17+、Maven 3.6+
- Node.js 20.19+（Vite 7 要求，22.12+ 亦可）
- MySQL 8.4+、Redis 6.2+
- Docker Engine / Desktop / Colima（推荐，用于完整本地环境）

### 1. Docker Compose（推荐）

```bash
git clone https://gitee.com/nevell/zhiblog.git
cd ZhiBlog
cp .env.example .env          # 按需修改关键配置；DB_NAME 可自定义，但须与库名一致
docker compose -f docker-compose.dev.yml up -d --build

docker compose -f docker-compose.dev.yml ps            # 查看状态
docker compose -f docker-compose.dev.yml logs -f zhi-admin
```

生产/接近生产改用 `docker-compose.prod.yml`。项目**没有**默认 `docker-compose.yml`，必须明确指定 dev 或 prod。

### 2. 手动开发启动（可选）

需自行准备 MySQL 与 Redis 并初始化数据库：

```bash
mysql -u root -p
CREATE DATABASE zhiblog CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
mysql -u root -p zhiblog < sql/00_init_database.sql
```

后端：

```bash
# 1) 从根目录安装各模块（zhi-system 以 jar 形式被 zhi-admin 依赖，
#    改过 zhi-system 后必须重新 install，否则 zhi-admin 用的是 ~/.m2 里的旧包）
mvn clean install -DskipTests

# 2) .env 会被 application.yml 的 spring.config.import 读到（./.env 或 ../.env）
#    但 SPRING_PROFILES_ACTIVE / LOGGING_LEVEL_ROOT / SECURITY_VALIDATION_ENABLED 这类「大写环境变量名」
#    只有在真正作为环境变量传入时才生效（properties 导入不做宽松绑定），所以宿主机运行仍先导入：
set -a; source .env; set +a

# 3) 启动
mvn -pl zhi-admin spring-boot:run
```

前端：

```bash
cd zhi-ui && npm install && npm run dev
```

> 常见坑：不导入 `.env` 直接 `mvn spring-boot:run` 时，`DB_USERNAME` 会回落成 `application.yml`
> 的默认值 `root`、密码为空，于是连到宿主机 3306 上的任意 MySQL 都会 `Access denied`。
> 若本机 3306 被占用，可把 `docker-compose.dev.yml` 里 mysql 的端口映射改成 `3307:3306`，
> 并设置 `DB_PORT=3307`（JDBC URL 已支持 `DB_PORT`）。

### 3. 升级已有数据库（重要）

所有表/列/索引/菜单/权限变更都收敛在唯一且**幂等**的 `sql/00_init_database.sql`，**已有库直接重跑**即可，会自动补齐：

- 表：媒体库 `blog_upload`、每日 PV/UV、通知、自定义页面、访问明细等
- 列：`blog_comment.like_count`、`blog_article.publish_time/format/content_md`、`blog_friend_link.email` 等
- 新菜单与按钮权限（含角色 1/2 分配）、`email_notify_enabled` 等设置种子
- 按已发布评论**重算评论数**
- 删除已下线且零引用的表（`QRTZ_*`、`sys_job*`、`gen_*`、`sys_post`、`sys_notice`、`blog_message`、`blog_bookmark`）及公告字典

```bash
mysql -u root -p zhiblog < sql/00_init_database.sql
```

> 数据卷已存在的 Docker 数据库**不会**再自动执行 `docker-entrypoint-initdb.d`，必须手动重跑一次。
> 注意幂等是靠 `INSERT IGNORE` 与「按标题判存在」实现的：**已存在的数据行不会被修复**，
> 所以 v1.4.2 的示例文章正文/分类标签要单独跑 `sql/99_fix_sample_articles_v1.4.2.sql`（新装库不需要）。
> **v1.4.3 必跑** `sql/99_fix_blog_user_type_v1.4.3.sql`：早期 `insertUser` 漏写 `user_type`，
> 存量注册用户被落成系统用户、因而看到「管理后台」入口；跑完后这些账号需**退出重新登录**才生效。
> 部署提示：`/sitemap.xml`、`/robots.txt` 在后端根路径，Nginx 同源反代时请转发到后端；PV/UV 曲线依赖每小时定时汇总（当天数据约 1 小时延迟）。

## 📁 项目结构

```
ZhiBlog/
├── zhi-admin/          # 后端主模块（启动入口 + 前台/个人中心控制器 + 定时任务）
├── zhi-system/         # 业务逻辑（Blog 管理控制器、Mapper、媒体/统计等）
├── zhi-framework/      # 框架核心（Security/JWT/过滤器）
├── zhi-common/         # 通用工具（Markdown 渲染、图片压缩、XSS）
├── zhi-ui/             # Vue3 + TS 前端（src/api、src/views/blog、src/views/admin）
├── sql/                # 数据库脚本（唯一初始化/迁移入口）
├── docs/               # 项目文档
├── docker-compose.dev.yml
└── docker-compose.prod.yml
```

## 🎯 核心功能

### 前台展示

- 首页/文章详情/分类/标签/归档/关于/作者主页/搜索页/自定义页面
- 分类与标签总览页；文章标签与作者名可点击
- 富文本与 Markdown 文章、定时发布、文章目录（TOC）、相关/热门文章、RSS
- 评论（游客/登录、回复、审核）、通知铃铛、个人中心
- 主题（浅色/深色/跟随系统 + mo-blog 主题），深浅色文字均按 WCAG AA 校验

### 后台管理

- 文章（草稿/发布/定时、Markdown 与富文本、置顶/推荐、版本历史与恢复，默认每篇保留最近 50 个版本）、分类、标签、评论（审核/导出）
- 全站备份/恢复（MySQL dump + uploadPath 打包，支持下载、删除与确认式恢复）
- 页面管理、友链管理
- 博客设置（站点信息 + 功能开关 + 邮件服务 + 防盗链域名 + SEO 优化）、媒体库、访问明细
- 用户 / 角色权限 / 系统 / 日志 / 监控

### 系统与统计

- 统一认证（JWT）、注册与邮箱找回密码（图形验证码 + 邮箱码防爆破）
- 图片压缩/缩放/水印上传并自动入库、防盗链（Referer 白名单后台可管理）、XSS 消毒
- 邮件通知（评论/回复/审核结果，可开关）+ 过期验证码定时清理
- 浏览量按访客 24h 去重；每日 PV/UV 聚合与曲线
- `/sitemap.xml` + `/robots.txt` + 前台动态 SEO meta
- Actuator 健康检查与指标、全局错误保护

## 🏗️ 技术栈

- **后端**：Spring Boot 3.5 / Java 17、MyBatis + PageHelper、MySQL 8.4、Redis 6.2、Spring Security 6 + JWT、flexmark（Markdown 渲染）、Thumbnailator（图片压缩）、Actuator
- **前端**：Vue 3.5 / TypeScript 5.9 / Vite 7、Element Plus 2.13、Pinia、Vue Router、Quill + marked、DOMPurify、ECharts

## 🔧 配置说明

环境变量模板见 `.env.example`，核心项：

```bash
# 数据库
DB_HOST=localhost
DB_USERNAME=zhiblog_app
DB_PASSWORD={your_app_password}
DB_ROOT_PASSWORD={your_root_password}
DB_NAME=zhiblog

# Redis
REDIS_HOST=localhost
REDIS_PORT=6379
REDIS_PASSWORD={your_password}

# JWT（≥64 字符）
R_TOKEN_SECRET={your_secret_key}
```

- `R_TOKEN_SECRET` 建议用 `openssl rand -base64 64` 生成
- 生产环境缺关键密钥时 `SecurityConfigValidator` 会**阻止启动**；开发环境可用 `SECURITY_VALIDATION_ENABLED=false` 跳过
- 邮件以 `MAIL_*` / yml 作为初值，**到后台 → 博客设置 → 邮件服务 填写并「测试连接」，保存后热更新生效、以数据库为准**；开发可设 `EMAIL_DEV_PRINT_CODE=true` 让验证码打印到控制台而不发信
- **用户注册默认关闭**：真实开关是 `sys_config` 的 `sys.account.registerUser`，且只认字面 `"true"`（`"1"`/`"on"` 都算关闭）。请从「博客设置 → 功能设置 → 用户注册」切换，**不要手改 SQL**——`sys_config` 有 Redis 缓存，直接改库不生效
- 防盗链（`referer_*`）与邮件通知（`email_notify_enabled`）默认取 .env/yml，**保存到后台设置后以数据库为准**
- 图片压缩见 `application.yml` 的 `image.compress`（默认开启，阈值 2MB、最大 2560×1440、头像 200、缩略图 400）
- **Actuator 监控入口**默认走同源 `/manage/actuator`（dev 由 Vite 代理、prod 由 Nginx 代理），也可在
  后台 → 博客设置 → 站点信息 → **监控入口** 单独填写其它地址；换域名**无需重新构建前端**。
  项目不再内置 Prometheus / Grafana，如需历史指标请接入外部监控服务
- 上传端点：`/common/upload[/compressed|avatar|thumbnail|article-cover|mobile|watermark]`、`/common/uploads`、用户头像 `/system/user/profile/avatar`（图片处理接口已于 v1.5.0 随 `SysImageController` 下线，压缩能力内置于上述上传端点）

## 📦 版本历史

### v1.6.2 (2026-12-13)

- 博主头像：首页侧边栏作者卡与页脚品牌位接入头像，换头像后前台立即生效
- 修复换头像不驱逐设置缓存、后台保存配置的 `setTimeout` 传参错误
- 错误响应恢复真实 HTTP 状态码；客户端 IP 判定补齐 IPv6；删除生产 nginx 的开发用 `/dev-api/` 反代
- 工程基建：7 个源码级契约测试、文档一致性脚本、pre-commit 钩子；详见 [发布说明](docs/releases/v1.6.2.md)

### v1.6.1 (2026-12-12)

- 标签、分类和关于页重构：标签索引/详情、分类栏目地图与父栏目聚合、关于页共享卡片和联系方式
- 修复 Mo-Blog 深色模式文章编辑器标题输入框浅底浅字
- 移除标签、分类和文章列表中的装饰性箭头；详见 [发布说明](docs/releases/v1.6.1.md)

### v1.6.0 (2026-12-12)

- 产品功能精简：移除文章收藏、文章/评论点赞、留言板、友链申请入口；移除通用岗位管理、通知公告（保留部门管理）；移除内置 Prometheus/Grafana，仅保留 Actuator。保留评论、通知、文章版本历史、备份恢复和友链展示/管理。数据库对应表暂时保留，重跑 `sql/00_init_database.sql` 自动清理旧菜单、授权和设置。同时升级 Spring Boot 3.5.16，新增 SQL 初始化/升级 CI 校验。详见 [发布说明](docs/releases/v1.6.0.md)

### v1.5.0 (2026-12-12)

- 后台功能精简：移除代码生成器、Quartz 定时任务和 Swagger；清理对应菜单、权限、路由与前端页面。数据库表暂时保留，重跑 `sql/00_init_database.sql` 自动清理旧菜单。详见 [发布说明](docs/releases/v1.5.0.md)

### v1.4.7 (2026-12-12)

- 修复全站备份恢复时，应用账号因备份内视图的 `DEFINER=root` 触发 MySQL `SYSTEM_USER` 权限错误：新备份默认排除 `v_index_usage`、`v_slow_queries`，旧备份请重新创建后再恢复
- 恢复前安全备份改为 `zhiblog-safety-*` 独立前缀；新增 `blog.backup.restore-safety-backup` 开关，默认开启
- 备份/恢复按钮增加并发保护，避免重复点击生成多个任务；详见 [发布说明](docs/releases/v1.4.7.md)

### v1.4.6 (2026-12-11)

- 文章版本历史（快照、标签、恢复、默认保留 50 版）；全站异步备份恢复（加密、manifest 校验、安全备份、维护模式、独立权限）；Release 镜像内置 `mysql-client`。详见 [发布说明](docs/releases/v1.4.6.md)

### v1.4.5 (2026-10-11)

- 文章删除改为移入回收站（保留 30 天，可恢复/彻底删除，到期定时自动清理），新增编辑器草稿自动保存、文章详情页代码高亮、媒体库删除前引用检查；注册流程新增用户协议与隐私政策（注册页勾选、前台全文页、后台可自定义）；关于页并入「页面管理」（由 `slug=about` 页面行驱动、导航入口随「导航显示」开关），原 `about_content` 设置退役——存量站点请跑 [`sql/99_fix_about_page_v1.4.5.sql`](sql/README.md) 迁移旧内容；新增页脚备案开关，留言板 / 友链申请 / 备案显示默认关闭；统计页 KPI 统一与空状态补齐、监控页深色适配；修复统计页饼图首屏不渲染、设置单键查询 `data` 恒空、本地裸跑 `.env` 读取失效。未改表结构，重跑 `sql/00_init_database.sql` 可补齐种子；详见 [发布说明](docs/releases/v1.4.5.md)

### v1.4.4 (2026-10-04)

- 评论区改为「顶级评论分页 + 回复随楼层返回」：支持楼中楼、最新/最早排序，回复也能点赞/回复/编辑/删除；评论增删改后接口回传文章已发布评论数。未改表结构，详见 [发布说明](docs/releases/v1.4.4.md)

### v1.4.3 (2026-10-03)

- 修复注册用户被当成系统用户（`user_type` 未持久化，自助注册的人会看到「管理后台」入口、点写文章 404）；新增留言板开关、评论分页、标签总览重设计与个人中心单栏重构，设计令牌收敛并修好深色模式多处隐形文字。表结构有变更（`blog_message.create_by/update_by`），重跑 `sql/00_init_database.sql` 即可补齐；**存量注册用户必须**再跑 [`sql/99_fix_blog_user_type_v1.4.3.sql`](sql/README.md) 并重新登录；详见 [发布说明](docs/releases/v1.4.3.md)

### v1.4.2 (2026-10-02)

- 主题「注册—邮件—评论」自助链路跑通：邮件服务可在后台配置并热更新、博客设置页改版、「用户注册」开关上设置页、前台登录用户可改删自己的评论；修复多标签文章详情页 500、登录用户评论被误拒「昵称不能为空」。未改表结构，但已有安装的示例文章数据需跑 [`sql/99_fix_sample_articles_v1.4.2.sql`](sql/README.md) 单独修复；详见 [发布说明](docs/releases/v1.4.2.md)

### v1.4.1 (2026-09-26)

- 上传后缀白名单移除 `html/htm`（任意登录用户可上传同源脚本页面窃取 token），上传目录补 `nosniff`
- 匿名评论与前台友链列表不再返回邮箱；客户端 IP 只采信可信代理的转发头并取最右一跳，限流/冷却/去重不再可伪造
- 生产不再把验证码打印到日志，zhi-admin 注入 `.env` 且端口仅绑定 `127.0.0.1`；nginx 放开上传上限并补齐 `/sitemap.xml`、`/robots.txt`、`/blog/rss` 反代
- 监控入口（Prometheus / Grafana / Actuator）地址可配置并随「站点访问地址」自动推导；修正友链审核语义反转
- 详见 [发布说明](docs/releases/v1.4.1.md)

### v1.4.0 (2026-09)

- 见 [发布说明](docs/releases/v1.4.0.md)，更细的变更记录见 git 历史

### v1.3.6 (2026-07-30)

- 主题系统优化（跟随系统模式图标与提示）、TypeScript 类型完善、搜索 500ms 防抖
- 错误处理与空 catch 优化、`getApiBaseUrl()` 动态适配、深色下博客设置页边框修复

### v1.3.0 ~ v1.3.5 (2026-01 ~ 2026-07)

- 统一认证 `UnifiedAuthController`：博客用户注册/登录/找回密码
- 三个注册缺陷修复（开关绕过、角色缺失静默失败、协议复选框装饰性）
- 合并 SQL 脚本为单文件 `00_init_database.sql`；统一版本号管理机制与全局错误保护
- Docker 开发库名统一为 `zhiblog`，精简为 dev/prod 两套 Compose 入口

### v1.2.x 及更早

- 标签管理与字段统一、验证码优化、生产安全配置、Actuator 监控等，详见 git 历史

## ❓ 常见问题

1. **升级后缺新菜单/新权限/新字段，或评论数不一致**：重跑 `sql/00_init_database.sql`（幂等，会补齐并重算评论数）；但**已存在的数据行不会被修复**，示例文章的正文与分类标签关联请单独跑 `sql/99_fix_sample_articles_v1.4.2.sql`；v1.4.3 起存量注册用户的 `user_type` 同理，跑 `sql/99_fix_blog_user_type_v1.4.3.sql` 后需重新登录
2. **「每日阅读 PV/UV」没有数据**：等定时任务（每小时）首次汇总；当天数据约 1 小时延迟
3. **`/sitemap.xml`、`/robots.txt` 404**：生产反代把这两个根路径转发到后端（:8080）
4. **邮箱验证码/通知邮件收不到**：到「博客设置 → 邮件服务」填 SMTP 并点「测试连接」（失败原因会直接显示），确认「邮件服务」卡片上的 dev-print-code 状态；开发期可设 `EMAIL_DEV_PRINT_CODE=true` 在控制台查看验证码
5. **注册页提示「未开放注册」**：`sys.account.registerUser` 默认关闭，去「博客设置 → 功能设置 → 用户注册」打开（只认字面 `true`，且必须走后台，直接改库不会生效）
6. **媒体删除后文件仍在 / 角色 2 看不到媒体管理**：前者是“尽力删除”（占用时仅删记录）；后者确认已重跑 00 并在角色管理中补勾权限
7. **个人中心 404、登录后闪退、改了前端代码页面没变化**：确认后端已重启；前端清浏览器缓存，容器内 dev server 已启用轮询监听
8. **Actuator 监控页打不开**：默认走同源 `/manage/actuator`，确认 Nginx 已反代 `/manage/`；也可在「博客设置 → 站点信息 → 监控入口」直接填写完整地址

## 📄 许可证

本项目基于 [MIT 许可证](LICENSE) 开源。

## 📊 项目信息

- **项目名称**：ZhiBlog - 知博　**当前版本**：v1.6.2　**Maven GroupId**：top.nevell
- **项目地址**：https://gitee.com/nevell/zhiblog
- **维护者**：nevell
- **最后更新**：2026-12-12
