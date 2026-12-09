# 全站备份与恢复

后台入口：**博客设置 → 备份恢复**。仅拥有 `blog:setting:list` / `blog:setting:edit` 权限的管理员可见。

## 备份包含什么

每次备份生成一个 zip，保存在服务器 `backup/` 目录：

- `database.sql`：`mysqldump` 导出的当前数据库（表结构与数据）
- `uploads/`：`ruoyi.profile`（默认 `./uploadPath`）下的全部上传文件

Docker 部署时 `backup/` 已挂载到宿主机，容器重建不会丢失备份。首次部署请确保宿主机 `backup/` 对容器运行用户可写（与 `uploadPath/` 的要求相同），否则创建备份会报目录不可写。

## 运行依赖

应用需要能调用 `mysqldump` 与 `mysql` 客户端：

- `Dockerfile-admin` 构建的开发/生产镜像已安装 `default-mysql-client`
- 直接运行 jar 或使用 `docker-compose.release.yml` 的 JRE 镜像时，需要自行安装 mysql-client
- 如客户端不在 PATH，可通过配置指定绝对路径：

```yaml
blog:
  backup:
    dir: ./backup
    mysqldump: /usr/bin/mysqldump
    mysql: /usr/bin/mysql
```

数据库连接信息复用 `spring.datasource.druid.master.*`，密码通过 `MYSQL_PWD` 环境变量传给子进程，不出现在命令行参数中。

## 恢复行为

恢复前必须在弹窗中输入 `RESTORE`，后端再次校验。

1. 解压备份到临时目录并校验 `database.sql`
2. 通过 `mysql` 执行 SQL——**会覆盖当前数据库的表结构与数据**
3. 把备份中的 `uploads/` 覆盖复制到当前上传目录；备份里没有的现有文件不会被删除

注意：

- 恢复期间应停止写入（维护模式），避免恢复过程中产生的新数据丢失
- 恢复不是跨表事务，SQL 成功但文件复制失败时仍会处于部分恢复状态
- 恢复会还原备份时刻的**表结构**；用旧版本备份恢复会回退 schema，恢复后请重跑当前版本的 `sql/00_init_database.sql` 补齐新增表/列
- 恢复会还原备份时刻的管理员账号、密码与登录态相关数据；恢复后建议重启后端服务，再刷新页面或重新登录
- 后端会尽力清理 `blog:*`、`sys_config:*`、`sys_dict:*` 缓存；重启可确保连接池与缓存完全回到干净状态
- 备份文件含数据库内容，下载与删除均要求管理员权限，请勿放到公开目录

## 手动验证

```bash
# 备份目录
ls -lh backup/

# 查看 zip 内容
unzip -l backup/zhiblog-backup-*.zip | head

# 仅校验 SQL 可读性（不会执行）
unzip -p backup/zhiblog-backup-*.zip database.sql | head
```
