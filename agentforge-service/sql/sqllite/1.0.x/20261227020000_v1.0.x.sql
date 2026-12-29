-- 2026.12.27：新增知识库模块数据表，支撑自定义知识库、语雀知识库同步与监控、向量化配置持久化
CREATE TABLE IF NOT EXISTS ai_knowledge_base (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name VARCHAR(255) NOT NULL,
    slug VARCHAR(255) NOT NULL DEFAULT '',
    description TEXT,
    type VARCHAR(50) NOT NULL,
    source_config TEXT,
    icon VARCHAR(255),
    is_public INTEGER NOT NULL DEFAULT 0,
    create_user_id INTEGER NOT NULL DEFAULT 1,
    collection_name VARCHAR(255),
    toc TEXT,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS ai_knowledge_document (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    knowledge_base_id INTEGER NOT NULL,
    name VARCHAR(255) NOT NULL,
    uuid VARCHAR(64) NOT NULL,
    parent_uuid VARCHAR(64),
    sort_order INTEGER DEFAULT 0,
    child_uuid VARCHAR(255),
    type VARCHAR(20) NOT NULL DEFAULT 'DOC',
    created_at DATETIME,
    content_updated_at DATETIME,
    published_at DATETIME,
    first_published_at DATETIME,
    markdown_content TEXT,
    origin_content TEXT,
    yuque_base_id INTEGER,
    book_id VARCHAR(255) DEFAULT '',
    visit_url VARCHAR(1024) DEFAULT '',
    source_type VARCHAR(50) NOT NULL DEFAULT 'CUSTOM',
    source_config TEXT,
    is_sync_embedding INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_kd_knowledge_base ON ai_knowledge_document (knowledge_base_id);
CREATE INDEX IF NOT EXISTS idx_kd_uuid ON ai_knowledge_document (uuid);
CREATE INDEX IF NOT EXISTS idx_kd_parent_uuid ON ai_knowledge_document (parent_uuid);
CREATE INDEX IF NOT EXISTS idx_kd_sync ON ai_knowledge_document (source_type, is_sync_embedding);

CREATE TABLE IF NOT EXISTS ai_knowledge_sync_record (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    type VARCHAR(64) NOT NULL,
    book_id VARCHAR(255),
    uuid VARCHAR(1024) DEFAULT '',
    start_time DATETIME,
    end_time DATETIME,
    total_documents INTEGER DEFAULT 0,
    synced_documents INTEGER DEFAULT 0,
    elapsed_millis INTEGER DEFAULT 0,
    status VARCHAR(20) NOT NULL DEFAULT 'RUNNING',
    exception TEXT,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS ai_knowledge_yuque_base (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name VARCHAR(255) NOT NULL,
    book_id VARCHAR(255) NOT NULL,
    url VARCHAR(512) NOT NULL,
    toc TEXT,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_yb_book_id ON ai_knowledge_yuque_base (book_id);

CREATE TABLE IF NOT EXISTS ai_knowledge_yuque_monitor_sync (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    monitor_dirction_name VARCHAR(255) NOT NULL,
    monitor_uuid VARCHAR(64) NOT NULL,
    knowledge_id INTEGER,
    monitor_status INTEGER NOT NULL DEFAULT 1,
    last_sync_time DATETIME,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    modify_time DATETIME DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_ms_knowledge_id ON ai_knowledge_yuque_monitor_sync (knowledge_id);

CREATE TABLE IF NOT EXISTS ai_knowledge_vector_config (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    config_key VARCHAR(128) NOT NULL,
    config_value TEXT,
    remark VARCHAR(512),
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_config_key ON ai_knowledge_vector_config (config_key);
