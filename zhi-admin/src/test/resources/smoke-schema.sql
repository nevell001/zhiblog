-- @SpringBootTest smoke 测试用的最小 H2 schema：只建启动阶段会被读到的 4 张表。
-- 完整 schema 在 sql/00_init_database.sql（那种 SQL 含 MySQL 存储过程，H2 解析不了）。
CREATE TABLE IF NOT EXISTS sys_config (
  config_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  config_name VARCHAR(100),
  config_key VARCHAR(100),
  config_value VARCHAR(1000),
  config_type CHAR(1),
  create_by VARCHAR(64),
  create_time TIMESTAMP,
  update_by VARCHAR(64),
  update_time TIMESTAMP,
  remark VARCHAR(500)
);

CREATE TABLE IF NOT EXISTS sys_dict_type (
  dict_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  dict_name VARCHAR(100),
  dict_type VARCHAR(100),
  status CHAR(1),
  create_by VARCHAR(64),
  create_time TIMESTAMP,
  update_by VARCHAR(64),
  update_time TIMESTAMP,
  remark VARCHAR(500)
);

CREATE TABLE IF NOT EXISTS sys_dict_data (
  dict_code BIGINT AUTO_INCREMENT PRIMARY KEY,
  dict_sort INT DEFAULT 0,
  dict_label VARCHAR(100),
  dict_value VARCHAR(100),
  dict_type VARCHAR(100),
  css_class VARCHAR(100),
  list_class VARCHAR(100),
  is_default CHAR(1),
  status CHAR(1),
  create_by VARCHAR(64),
  create_time TIMESTAMP,
  update_by VARCHAR(64),
  update_time TIMESTAMP,
  remark VARCHAR(500)
);

CREATE TABLE IF NOT EXISTS blog_setting (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  config_key VARCHAR(64) NOT NULL,
  config_value CLOB,
  description VARCHAR(255),
  create_time TIMESTAMP,
  update_time TIMESTAMP
);
