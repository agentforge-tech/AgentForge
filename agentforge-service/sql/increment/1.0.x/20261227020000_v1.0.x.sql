-- 2026.12.27：新增知识库模块数据表，支撑自定义知识库、语雀知识库同步与监控、向量化配置持久化
-- 默认数据库：agentforge
USE `agentforge`;

CREATE TABLE IF NOT EXISTS `ai_knowledge_base` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `name` VARCHAR(255) NOT NULL COMMENT '知识库名称',
    `slug` VARCHAR(255) NOT NULL DEFAULT '' COMMENT '知识库稳定标识（用于访问链接等）',
    `description` TEXT COMMENT '知识库描述',
    `type` VARCHAR(50) NOT NULL COMMENT '知识库类型：CUSTOM 自定义 / YUQUE 语雀',
    `source_config` LONGTEXT COMMENT '来源相关配置 JSON（语雀 url+token 等）',
    `icon` VARCHAR(255) DEFAULT NULL COMMENT '知识库图标',
    `is_public` INT NOT NULL DEFAULT 0 COMMENT '是否公开：0 非公开、1 公开',
    `create_user_id` BIGINT NOT NULL DEFAULT 1 COMMENT '创建者ID',
    `collection_name` VARCHAR(255) DEFAULT NULL COMMENT '关联的向量库集合名称',
    `toc` LONGTEXT COMMENT 'toc 大纲结构 JSON',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `modify_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    PRIMARY KEY (`id`),
    KEY `idx_kb_create_user` (`create_user_id`),
    KEY `idx_kb_type` (`type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='通用知识库表';

CREATE TABLE IF NOT EXISTS `ai_knowledge_document` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `knowledge_base_id` BIGINT NOT NULL COMMENT '所属知识库ID',
    `name` VARCHAR(255) NOT NULL COMMENT '文档/目录名称',
    `uuid` VARCHAR(64) NOT NULL COMMENT '文档唯一ID',
    `parent_uuid` VARCHAR(64) DEFAULT NULL COMMENT '父节点UUID',
    `sort_order` INT DEFAULT 0 COMMENT '同级排序号',
    `child_uuid` VARCHAR(255) DEFAULT NULL COMMENT '子节点ID集合（语雀原始字段）',
    `type` VARCHAR(20) NOT NULL DEFAULT 'DOC' COMMENT '节点类型：DOC 文档 / DIR 目录 / TITLE 目录 / LINK 链接',
    `created_at` DATETIME DEFAULT NULL COMMENT '创建时间',
    `content_updated_at` DATETIME DEFAULT NULL COMMENT '内容更新时间',
    `published_at` DATETIME DEFAULT NULL COMMENT '发布时间',
    `first_published_at` DATETIME DEFAULT NULL COMMENT '首次发布时间',
    `markdown_content` LONGTEXT COMMENT 'Markdown 正文',
    `origin_content` LONGTEXT COMMENT '原始内容',
    `yuque_base_id` BIGINT DEFAULT NULL COMMENT '关联语雀原始知识库ID',
    `book_id` VARCHAR(255) DEFAULT '' COMMENT '语雀原始 bookId',
    `visit_url` VARCHAR(1024) DEFAULT '' COMMENT '访问链接',
    `source_type` VARCHAR(50) NOT NULL DEFAULT 'CUSTOM' COMMENT '来源类型：CUSTOM / YUQUE',
    `source_config` LONGTEXT COMMENT '来源配置',
    `is_sync_embedding` TINYINT NOT NULL DEFAULT 0 COMMENT '向量同步状态：0 未同步、1 已同步',
    PRIMARY KEY (`id`),
    KEY `idx_kd_knowledge_base` (`knowledge_base_id`),
    KEY `idx_kd_uuid` (`uuid`),
    KEY `idx_kd_parent_uuid` (`parent_uuid`),
    KEY `idx_kd_sync` (`source_type`, `is_sync_embedding`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='通用知识库文档表';

CREATE TABLE IF NOT EXISTS `ai_knowledge_sync_record` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `type` VARCHAR(64) NOT NULL COMMENT '同步类型：FULL/DIRECTORY/DOCUMENT/YUQUE_DIRECTORY_INCREMENTAL/CUSTOM_ZIP_IMPORT/CUSTOM_ZIP_EXPORT',
    `book_id` VARCHAR(255) DEFAULT NULL COMMENT '知识库ID 或语雀 bookId',
    `uuid` VARCHAR(1024) DEFAULT '' COMMENT '目录/文档 uuid 或说明',
    `start_time` DATETIME DEFAULT NULL COMMENT '开始时间',
    `end_time` DATETIME DEFAULT NULL COMMENT '结束时间',
    `total_documents` INT DEFAULT 0 COMMENT '总文档数',
    `synced_documents` INT DEFAULT 0 COMMENT '已同步文档数',
    `elapsed_millis` BIGINT DEFAULT 0 COMMENT '耗时(毫秒)',
    `status` VARCHAR(20) NOT NULL DEFAULT 'RUNNING' COMMENT '状态：RUNNING/SUCCESS/FAILED',
    `exception` LONGTEXT COMMENT '异常堆栈',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `modify_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    PRIMARY KEY (`id`),
    KEY `idx_sr_book_id` (`book_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='知识库同步记录表';

CREATE TABLE IF NOT EXISTS `ai_knowledge_yuque_base` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `name` VARCHAR(255) NOT NULL COMMENT '语雀知识库名称',
    `book_id` VARCHAR(255) NOT NULL COMMENT '语雀知识库ID',
    `url` VARCHAR(512) NOT NULL COMMENT '语雀知识库URL',
    `toc` LONGTEXT COMMENT '语雀目录大纲 JSON',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `modify_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    PRIMARY KEY (`id`),
    KEY `idx_yb_book_id` (`book_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='语雀知识库基础表';

CREATE TABLE IF NOT EXISTS `ai_knowledge_yuque_monitor_sync` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `monitor_dirction_name` VARCHAR(255) NOT NULL COMMENT '监控目录名称',
    `monitor_uuid` VARCHAR(64) NOT NULL COMMENT '监控目录UUID',
    `knowledge_id` BIGINT DEFAULT NULL COMMENT '知识库ID',
    `monitor_status` TINYINT NOT NULL DEFAULT 1 COMMENT '监控开关：0 关闭、1 开启',
    `last_sync_time` DATETIME DEFAULT NULL COMMENT '最后一次同步时间',
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `modify_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    PRIMARY KEY (`id`),
    KEY `idx_ms_knowledge_id` (`knowledge_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='语雀知识库目录监控同步表';

CREATE TABLE IF NOT EXISTS `ai_knowledge_vector_config` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `config_key` VARCHAR(128) NOT NULL COMMENT '配置键',
    `config_value` LONGTEXT COMMENT '配置值',
    `remark` VARCHAR(512) DEFAULT NULL COMMENT '配置说明',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `modify_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_config_key` (`config_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='知识库向量化持久化配置表';
