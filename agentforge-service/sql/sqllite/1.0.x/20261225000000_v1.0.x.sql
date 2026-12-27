-- 2026.12.25：新增本地插件（内置插件工具）分类表、定义表、用户安装表，并内置 OpenReach / 本地时间两个插件种子（SQLite 版）
-- 定义表由 SQL 种子维护（全用户共享），安装表记录用户创建的插件实例（plugin_config 安装时按 default_config 初始化）

CREATE TABLE IF NOT EXISTS ai_plugin_local_category (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    name         TEXT    NOT NULL,
    description  TEXT             DEFAULT NULL,
    icon         TEXT             DEFAULT NULL,
    sort_order   INTEGER NOT NULL DEFAULT 0,
    status       INTEGER NOT NULL DEFAULT 1,
    is_deleted   INTEGER NOT NULL DEFAULT 0,
    create_time  TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_time  TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS ai_plugin_local (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    code           TEXT    NOT NULL,
    name           TEXT    NOT NULL,
    description    TEXT             DEFAULT NULL,
    icon           TEXT             DEFAULT NULL,
    impl           TEXT    NOT NULL,
    version        TEXT    NOT NULL DEFAULT '1.0.0',
    category_id    INTEGER          DEFAULT NULL,
    tools          TEXT             DEFAULT NULL,
    config_schema  TEXT             DEFAULT NULL,
    default_config TEXT             DEFAULT NULL,
    status         INTEGER NOT NULL DEFAULT 1,
    sort_order     INTEGER NOT NULL DEFAULT 0,
    create_user_id INTEGER NOT NULL DEFAULT 1,
    is_deleted     INTEGER NOT NULL DEFAULT 0,
    create_time    TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_time    TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS ai_plugin_local_install (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    plugin_id      INTEGER NOT NULL,
    instance_name  TEXT    NOT NULL,
    create_user_id INTEGER NOT NULL DEFAULT 1,
    plugin_config  TEXT             DEFAULT NULL,
    status         INTEGER NOT NULL DEFAULT 1,
    is_deleted     INTEGER NOT NULL DEFAULT 0,
    create_time    TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_time    TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_ai_plugin_local_code ON ai_plugin_local (code);
CREATE INDEX IF NOT EXISTS idx_ai_plugin_local_install_user ON ai_plugin_local_install (create_user_id, plugin_id);

-- 分类种子
INSERT OR IGNORE INTO ai_plugin_local_category (id, name, description, icon, sort_order, status, is_deleted)
VALUES
    (1, '联网搜索', '网页搜索、网页读取等联网能力', '🌐', 1, 1, 0),
    (2, '数据库', 'SQL 执行、数据查询能力', '🗄', 2, 1, 0),
    (3, '文件处理', '本地文件读写与解析', '📁', 3, 1, 0),
    (4, '系统工具', '时间等本地系统工具', '🕒', 4, 1, 0);

-- 内置插件种子（类型一：需要安装初始化参数）OpenReach 联网插件
INSERT OR IGNORE INTO ai_plugin_local
    (id, code, name, description, icon, impl, version, category_id, tools,
     config_schema, default_config, status, sort_order, create_user_id, is_deleted)
VALUES
    (1, 'openreach', 'OpenReach 联网工具', '联网搜索、网页读取、图片搜索与安全 curl 四个本地工具', '🌐',
     'cloud.changlu.agentforge.service.plugins.openreach.provider.OpenReachLocalPluginProvider', '1.0.0', 1,
     '[{"name":"webSearch","description":"公开网页搜索，返回候选结果(title/url/snippet)","defaultEnabled":1,"sortOrder":1},{"name":"webImageSearch","description":"公开网页图片搜索","defaultEnabled":1,"sortOrder":2},{"name":"webRead","description":"读取公开网页正文","defaultEnabled":1,"sortOrder":3},{"name":"webCurl","description":"安全只读 curl（GitHub API/公开 JSON/源码）","defaultEnabled":1,"sortOrder":4}]',
     '[{"name":"baseUrl","label":"OpenReach 服务地址","data_type_value":1,"required":1,"default_value":"https://openreach.example.com","description":"OpenReach 基础地址","sort_order":1},{"name":"timeout","label":"请求超时（秒）","data_type_value":2,"required":0,"default_value":"30","description":"HTTP 超时时间","sort_order":2}]',
     '{"baseUrl":"https://openreach.example.com","timeout":"30"}',
     1, 1, 1, 0);

-- 内置插件种子（类型二：无安装参数，安装即用）本地时间插件
INSERT OR IGNORE INTO ai_plugin_local
    (id, code, name, description, icon, impl, version, category_id, tools,
     config_schema, default_config, status, sort_order, create_user_id, is_deleted)
VALUES
    (2, 'localtime', '本地时间工具', '获取当前时间与今天日期的本地工具', '🕒',
     'cloud.changlu.agentforge.service.plugins.localtime.LocalTimeLocalPluginProvider', '1.0.0', 4,
     '[{"name":"now","description":"获取当前时间","defaultEnabled":1,"sortOrder":1},{"name":"today","description":"获取今天日期","defaultEnabled":1,"sortOrder":2}]',
     NULL, NULL,
     1, 2, 1, 0);
