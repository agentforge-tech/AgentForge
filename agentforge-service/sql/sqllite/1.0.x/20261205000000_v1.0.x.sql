-- 2026.12.05：迁移 Agent 周期任务调度模块，新增调度链路五张表（SQLite）
-- SQLite 无 CREATE DATABASE/USE 语句；时间字段使用 TEXT，兼容当前 SqliteDateTypeHandler。

CREATE TABLE IF NOT EXISTS ai_agent_task_shade (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    aid           TEXT    NOT NULL,
    task_name     TEXT    NOT NULL,
    user_id       TEXT    NOT NULL,
    point_desc    TEXT,
    schedule_conf TEXT    NOT NULL,
    schedule_type INTEGER NOT NULL DEFAULT 0,
    is_commit     INTEGER NOT NULL DEFAULT 0,
    is_deleted    INTEGER NOT NULL DEFAULT 0,
    create_time   TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_time   TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_ai_agent_task_aid
    ON ai_agent_task_shade (aid, is_deleted);
CREATE INDEX IF NOT EXISTS idx_ai_agent_task_user
    ON ai_agent_task_shade (user_id, is_deleted);

CREATE TABLE IF NOT EXISTS schedule_task_shade (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    task_id       INTEGER NOT NULL,
    task_type     INTEGER NOT NULL DEFAULT 1,
    task_conf     TEXT    NOT NULL,
    aid           TEXT    NOT NULL,
    task_name     TEXT    NOT NULL,
    user_id       TEXT    NOT NULL,
    schedule_conf TEXT    NOT NULL,
    schedule_type INTEGER NOT NULL DEFAULT 0,
    commit_time   TEXT             DEFAULT NULL,
    is_deleted    INTEGER NOT NULL DEFAULT 0,
    create_time   TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_time   TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_schedule_task_task_id
    ON schedule_task_shade (task_id, is_deleted);
CREATE INDEX IF NOT EXISTS idx_schedule_task_aid
    ON schedule_task_shade (aid, is_deleted);

CREATE TABLE IF NOT EXISTS schedule_job (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    aid             TEXT    NOT NULL,
    task_id         INTEGER NOT NULL,
    user_id         TEXT    NOT NULL,
    job_id          TEXT    NOT NULL,
    application_id  TEXT             DEFAULT NULL,
    job_name        TEXT    NOT NULL,
    cyc_time        TEXT    NOT NULL,
    exec_start_time TEXT             DEFAULT NULL,
    exec_end_time   TEXT             DEFAULT NULL,
    status          INTEGER NOT NULL DEFAULT 0,
    is_deleted      INTEGER NOT NULL DEFAULT 0,
    create_time     TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_time     TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_schedule_job_task_time
    ON schedule_job (task_id, cyc_time, is_deleted);
CREATE INDEX IF NOT EXISTS idx_schedule_job_aid_time
    ON schedule_job (aid, cyc_time, is_deleted);
CREATE INDEX IF NOT EXISTS idx_schedule_job_job_id
    ON schedule_job (job_id);

CREATE TABLE IF NOT EXISTS schedule_job_expand (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    job_id          TEXT    NOT NULL,
    user_id         TEXT    NOT NULL,
    log_info        TEXT             DEFAULT NULL,
    exec_start_time TEXT             DEFAULT NULL,
    exec_end_time   TEXT             DEFAULT NULL,
    status          INTEGER NOT NULL DEFAULT 0,
    is_deleted      INTEGER NOT NULL DEFAULT 0,
    create_time     TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_time     TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_schedule_job_expand_job_id
    ON schedule_job_expand (job_id, is_deleted);

CREATE TABLE IF NOT EXISTS schedule_job_build_trigger (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    trigger_time TEXT    NOT NULL,
    build_status INTEGER NOT NULL DEFAULT 0,
    error_msg    TEXT             DEFAULT NULL,
    is_deleted   INTEGER NOT NULL DEFAULT 0,
    create_time  TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_time  TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_schedule_build_trigger_time
    ON schedule_job_build_trigger (trigger_time, build_status, is_deleted);

-- 2026.12.09：引入任务实例队列表，作为内存资源队列的溢出/提交DB记录（SQLite）
CREATE TABLE IF NOT EXISTS schedule_job_queue (
    id                  INTEGER PRIMARY KEY AUTOINCREMENT,
    job_id              TEXT    NOT NULL,
    queue_resource_name TEXT    NOT NULL,
    task_id             INTEGER NOT NULL,
    aid                 TEXT    NOT NULL,
    stage               INTEGER NOT NULL DEFAULT 0,
    retry_count         INTEGER NOT NULL DEFAULT 0,
    next_retry_time     TEXT             DEFAULT NULL,
    is_deleted          INTEGER NOT NULL DEFAULT 0,
    create_time         TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_time         TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_schedule_job_queue_job_id ON schedule_job_queue (job_id);
CREATE INDEX IF NOT EXISTS idx_schedule_job_queue_resource_stage ON schedule_job_queue (queue_resource_name, stage, is_deleted);
CREATE INDEX IF NOT EXISTS idx_schedule_job_queue_next_retry ON schedule_job_queue (stage, is_deleted, next_retry_time);
