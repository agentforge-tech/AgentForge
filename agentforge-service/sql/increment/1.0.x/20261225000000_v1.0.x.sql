-- 2026.12.25：新增本地插件（内置插件工具）分类表、定义表、用户安装表，并内置 OpenReach / 本地时间两个插件种子。
-- 定义表由 SQL 种子维护（全用户共享），安装表记录用户创建的插件实例（plugin_config 安装时按 default_config 初始化）。
USE `agentforge`;

CREATE TABLE IF NOT EXISTS `ai_plugin_local_category` (
    `id`             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `name`           VARCHAR(64)  NOT NULL COMMENT '分类名称',
    `description`    VARCHAR(512)          DEFAULT NULL COMMENT '分类描述',
    `icon`           VARCHAR(64)           DEFAULT NULL COMMENT '分类图标',
    `sort_order`     INT          NOT NULL DEFAULT 0 COMMENT '排序（越小越靠前）',
    `status`         TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：0停用 1启用',
    `is_deleted`     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0否 1是',
    `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `modify_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='本地插件分类表';

CREATE TABLE IF NOT EXISTS `ai_plugin_local` (
    `id`             BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `code`           VARCHAR(64)   NOT NULL COMMENT '插件编码（唯一，如 openreach）',
    `name`           VARCHAR(128)  NOT NULL COMMENT '插件名称',
    `description`    VARCHAR(1024)          DEFAULT NULL COMMENT '插件描述',
    `icon`           VARCHAR(64)            DEFAULT NULL COMMENT '插件图标',
    `impl`           VARCHAR(512)  NOT NULL COMMENT 'Provider 实现类全类路径（实现 LocalPluginProvider）',
    `version`        VARCHAR(32)   NOT NULL DEFAULT '1.0.0' COMMENT '插件版本',
    `category_id`    BIGINT                 DEFAULT NULL COMMENT '分类ID，关联 ai_plugin_local_category',
    `tools`          TEXT                   DEFAULT NULL COMMENT '工具组JSON：[{"name","description","defaultEnabled","sortOrder"}]',
    `config_schema`  TEXT                   DEFAULT NULL COMMENT '安装参数声明JSON，为NULL表示无参插件',
    `default_config` TEXT                   DEFAULT NULL COMMENT '默认安装参数JSON，安装时初始化 plugin_config',
    `status`         TINYINT       NOT NULL DEFAULT 1 COMMENT '状态：0已下架 1可安装',
    `sort_order`     INT           NOT NULL DEFAULT 0 COMMENT '排序',
    `create_user_id` BIGINT        NOT NULL DEFAULT 1 COMMENT '创建人',
    `is_deleted`     TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除：0否 1是',
    `create_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `modify_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    PRIMARY KEY (`id`),
    KEY `idx_plugin_local_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='本地插件定义表（内置插件，SQL种子维护）';

CREATE TABLE IF NOT EXISTS `ai_plugin_local_install` (
    `id`             BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键ID（插件实例ID）',
    `plugin_id`      BIGINT        NOT NULL COMMENT '插件定义ID',
    `instance_name`  VARCHAR(128)  NOT NULL COMMENT '实例名称（同一插件可创建多个实例）',
    `create_user_id` BIGINT        NOT NULL DEFAULT 1 COMMENT '安装用户',
    `plugin_config`  TEXT                   DEFAULT NULL COMMENT '实际生效安装参数JSON（安装时 = default_config）',
    `status`         TINYINT       NOT NULL DEFAULT 1 COMMENT '状态：0停用 1启用（插件级）',
    `is_deleted`     TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除：0否 1是（卸载）',
    `create_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `modify_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    PRIMARY KEY (`id`),
    KEY `idx_plugin_local_install_user` (`create_user_id`, `plugin_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='本地插件用户安装表（插件实例）';

-- 分类种子
INSERT IGNORE INTO `ai_plugin_local_category` (`id`, `name`, `description`, `icon`, `sort_order`, `status`, `is_deleted`)
VALUES
    (1, '联网搜索', '网页搜索、网页读取等联网能力', '🌐', 1, 1, 0),
    (2, '数据库', 'SQL 执行、数据查询能力', '🗄', 2, 1, 0),
    (3, '文件处理', '本地文件读写与解析', '📁', 3, 1, 0),
    (4, '系统工具', '时间等本地系统工具', '🕒', 4, 1, 0);

-- 内置插件种子（类型一：需要安装初始化参数）
INSERT IGNORE INTO `ai_plugin_local`
    (`id`, `code`, `name`, `description`, `icon`, `impl`, `version`, `category_id`, `tools`,
     `config_schema`, `default_config`, `status`, `sort_order`, `create_user_id`, `is_deleted`)
VALUES
    (1, 'openreach', 'OpenReach 联网工具', '联网搜索、网页读取、图片搜索与安全 curl 四个本地工具', '🌐',
     'cloud.changlu.agentforge.service.plugins.openreach.provider.OpenReachLocalPluginProvider', '1.0.0', 1,
     '[{"name":"webSearch","description":"公开网页搜索，返回候选结果(title/url/snippet)","defaultEnabled":1,"sortOrder":1},{"name":"webImageSearch","description":"公开网页图片搜索","defaultEnabled":1,"sortOrder":2},{"name":"webRead","description":"读取公开网页正文","defaultEnabled":1,"sortOrder":3},{"name":"webCurl","description":"安全只读 curl（GitHub API/公开 JSON/源码）","defaultEnabled":1,"sortOrder":4}]',
     '[{"name":"baseUrl","label":"OpenReach 服务地址","data_type_value":1,"required":1,"default_value":"https://openreach.example.com","description":"OpenReach 基础地址","sort_order":1},{"name":"timeout","label":"请求超时（秒）","data_type_value":2,"required":0,"default_value":"30","description":"HTTP 超时时间","sort_order":2}]',
     '{"baseUrl":"https://openreach.example.com","timeout":"30"}',
     1, 1, 1, 0);

-- 内置插件种子（类型二：无安装参数，安装即用）
INSERT IGNORE INTO `ai_plugin_local`
    (`id`, `code`, `name`, `description`, `icon`, `impl`, `version`, `category_id`, `tools`,
     `config_schema`, `default_config`, `status`, `sort_order`, `create_user_id`, `is_deleted`)
VALUES
    (2, 'localtime', '本地时间工具', '获取当前时间与今天日期的本地工具', '🕒',
     'cloud.changlu.agentforge.service.plugins.localtime.LocalTimeLocalPluginProvider', '1.0.0', 4,
     '[{"name":"now","description":"获取当前时间","defaultEnabled":1,"sortOrder":1},{"name":"today","description":"获取今天日期","defaultEnabled":1,"sortOrder":2}]',
     NULL, NULL,
     1, 2, 1, 0);
