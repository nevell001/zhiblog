#!/usr/bin/env bash
# 验证 sql/00_init_database.sql：
#   1. 全新建库连续执行两次（幂等）
#   2. 可选：先用 v1.5.0 旧脚本建库，再升级到当前脚本（模拟存量库迁移）
#
# 需要 MySQL 8.4+ 和 root 权限（脚本内含 CREATE DATABASE / CREATE USER）。
# 用法：
#   MYSQL_ROOT_PASSWORD=... bash scripts/verify-sql.sh
#   MYSQL_ROOT_PASSWORD=... VERIFY_UPGRADE=1 bash scripts/verify-sql.sh

set -euo pipefail

MYSQL_HOST="${MYSQL_HOST:-127.0.0.1}"
MYSQL_PORT="${MYSQL_PORT:-3306}"
MYSQL_USER="${MYSQL_USER:-root}"
MYSQL_PASSWORD="${MYSQL_PASSWORD:-${MYSQL_ROOT_PASSWORD:-}}"
MYSQL_DATABASE="${MYSQL_DATABASE:-zhiblog}"
VERIFY_UPGRADE="${VERIFY_UPGRADE:-0}"

if [[ -z "${MYSQL_PASSWORD}" ]]; then
  echo "MYSQL_ROOT_PASSWORD 或 MYSQL_PASSWORD 未设置" >&2
  exit 2
fi

MYSQL=(mysql --protocol=tcp -h "${MYSQL_HOST}" -P "${MYSQL_PORT}" -u "${MYSQL_USER}" -p"${MYSQL_PASSWORD}")

run_file() {
  local file="$1"
  # 00 脚本不再 CREATE/USE 数据库，库名完全由这里传入（默认 zhiblog，可用 MYSQL_DATABASE 覆盖）
  "${MYSQL[@]}" --database="${MYSQL_DATABASE}" < "${file}"
}

query() {
  "${MYSQL[@]}" -N -B -e "$1"
}

reset_database() {
  "${MYSQL[@]}" -e "DROP DATABASE IF EXISTS \`${MYSQL_DATABASE}\`; CREATE DATABASE \`${MYSQL_DATABASE}\` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
}

assert_eq() {
  local label="$1" expected="$2" actual="$3"
  if [[ "${expected}" != "${actual}" ]]; then
    echo "FAIL ${label}: expected=${expected} actual=${actual}" >&2
    exit 1
  fi
  echo "OK   ${label}=${actual}"
}

assert_core_schema() {
  assert_eq "blog_article_revision 表" "1" "$(query "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='${MYSQL_DATABASE}' AND table_name='blog_article_revision';")"
  assert_eq "已下线菜单残留" "0" "$(query "SELECT COUNT(*) FROM \`${MYSQL_DATABASE}\`.sys_menu WHERE menu_id IN (104,1041,1042,1043,1044,1045,107,1071,1072,1073,1074,110,1101,1102,1103,1104,1105,1106,1107,1108,115,116,1161,1162,1163,1164,1165,1166,1167,117,2008,20090,20091,20092,20093,20094,5002,5003,5004,5005);")"
  assert_eq "已下线设置残留" "0" "$(query "SELECT COUNT(*) FROM \`${MYSQL_DATABASE}\`.blog_setting WHERE config_key IN ('like_enabled','guestbook_enabled','friend_link_apply_enabled','friend_link_apply_notice','prometheus_url','grafana_url','blog_signature','blog_start_time','author_description','zhihu_url','header_background','sidebar_style','hot_article_count','recent_comment_count','greeting_message');")"
  assert_eq "首页每页文章数种子存在" "1" "$(query "SELECT COUNT(*) FROM \`${MYSQL_DATABASE}\`.blog_setting WHERE config_key='page_size';")"
  assert_eq "Actuator 菜单" "2" "$(query "SELECT COUNT(*) FROM \`${MYSQL_DATABASE}\`.sys_menu WHERE menu_id IN (5000,5001);")"
  assert_eq "Actuator 设置" "1" "$(query "SELECT COUNT(*) FROM \`${MYSQL_DATABASE}\`.blog_setting WHERE config_key='actuator_url';")"
  assert_eq "已下线死表残留" "0" "$(query "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='${MYSQL_DATABASE}' AND table_name IN ('sys_post','sys_user_post','sys_notice','sys_job','sys_job_log','gen_table','gen_table_column','blog_bookmark','blog_message','QRTZ_JOB_DETAILS','QRTZ_TRIGGERS','QRTZ_SIMPLE_TRIGGERS','QRTZ_CRON_TRIGGERS','QRTZ_BLOB_TRIGGERS','QRTZ_CALENDARS','QRTZ_PAUSED_TRIGGER_GRPS','QRTZ_FIRED_TRIGGERS','QRTZ_SCHEDULER_STATE','QRTZ_LOCKS','QRTZ_SIMPROP_TRIGGERS');")"
  assert_eq "公告字典残留" "0" "$(query "SELECT COUNT(*) FROM \`${MYSQL_DATABASE}\`.sys_dict_type WHERE dict_type IN ('sys_notice_type','sys_notice_status');")"
  assert_eq "theme_color 旧副本残留" "0" "$(query "SELECT COUNT(*) FROM \`${MYSQL_DATABASE}\`.sys_config WHERE config_key='theme_color';")"
  assert_eq "重复索引残留" "0" "$(query "SELECT COUNT(*) FROM (SELECT table_name, cols FROM (SELECT table_name, GROUP_CONCAT(column_name ORDER BY seq_in_index) cols FROM information_schema.STATISTICS WHERE table_schema='${MYSQL_DATABASE}' AND index_name <> 'PRIMARY' GROUP BY table_name, index_name) i GROUP BY table_name, cols HAVING COUNT(*) > 1) dup;")"
}

echo "== 全新建库两次 =="
reset_database
run_file sql/00_init_database.sql
run_file sql/00_init_database.sql
assert_core_schema

if [[ "${VERIFY_UPGRADE}" == "1" ]]; then
  echo "== 旧库升级（v1.5.0 -> 当前） =="
  reset_database
  # v1.5.0 的脚本自带 CREATE DATABASE/USE zhiblog；去掉这两行，让升级测试也遵循 MYSQL_DATABASE
  git show v1.5.0:sql/00_init_database.sql | sed -e '/^CREATE DATABASE IF NOT EXISTS zhiblog /d' -e '/^USE zhiblog;/d' > /tmp/zhiblog-v1.5.0.sql
  run_file /tmp/zhiblog-v1.5.0.sql
  # 模拟未执行过版本表迁移的旧库：旧脚本里如果已有该表，删掉后再验证新脚本会补建
  query "DROP TABLE IF EXISTS \`${MYSQL_DATABASE}\`.blog_article_revision;"
  run_file sql/00_init_database.sql
  assert_core_schema
fi

echo "SQL 验证通过"
