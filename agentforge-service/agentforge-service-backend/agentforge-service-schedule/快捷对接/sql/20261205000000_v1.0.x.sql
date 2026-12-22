-- 2026.12.05：迁移 Agent 周期任务调度模块，新增任务定义、周期任务、实例及构建记录表
-- 参考：Agent 任务调度 & 实例生成设计；代码实际使用 application_id 保存运行会话标识。
USE `agentforge`;

CREATE TABLE IF NOT EXISTS `ai_agent_task_shade` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `aid`           VARCHAR(64)  NOT NULL COMMENT 'Agent唯一标识',
    `task_name`     VARCHAR(100) NOT NULL COMMENT '任务名称',
    `user_id`       VARCHAR(64)  NOT NULL COMMENT '创建用户ID',
    `point_desc`    TEXT                  COMMENT '触发时交给Agent执行的任务Prompt',
    `schedule_conf` JSON         NOT NULL COMMENT '调度配置JSON',
    `schedule_type` TINYINT      NOT NULL DEFAULT 0 COMMENT '调度状态：0正常，1冻结',
    `is_commit`     TINYINT      NOT NULL DEFAULT 0 COMMENT '是否已提交：0否，1是',
    `is_deleted`    TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0否，1是',
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `modify_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_ai_agent_task_aid` (`aid`, `is_deleted`),
    KEY `idx_ai_agent_task_user` (`user_id`, `is_deleted`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'Agent调度任务定义';

CREATE TABLE IF NOT EXISTS `schedule_task_shade` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `task_id`       BIGINT       NOT NULL COMMENT '关联ai_agent_task_shade.id',
    `task_type`     TINYINT      NOT NULL DEFAULT 1 COMMENT '任务类型：1=Agent',
    `task_conf`     JSON         NOT NULL COMMENT '任务执行配置JSON，结构由task_type决定；task_type=1时为{aid,pointDesc}',
    `aid`           VARCHAR(64)  NOT NULL COMMENT 'Agent唯一标识（task_conf.aid的可索引冗余列，用于级联删除/权限过滤）',
    `task_name`     VARCHAR(100) NOT NULL COMMENT '任务名称',
    `user_id`       VARCHAR(64)  NOT NULL COMMENT '创建用户ID',
    `schedule_conf` JSON         NOT NULL COMMENT '调度配置JSON',
    `schedule_type` TINYINT      NOT NULL DEFAULT 0 COMMENT '调度状态：0正常，1冻结',
    `commit_time`   DATETIME              COMMENT '提交调度时间',
    `is_deleted`    TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0否，1是',
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `modify_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_schedule_task_task_id` (`task_id`, `is_deleted`),
    KEY `idx_schedule_task_aid` (`aid`, `is_deleted`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '已提交Agent周期任务';

CREATE TABLE IF NOT EXISTS `schedule_job` (
    `id`              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `aid`             VARCHAR(64)  NOT NULL COMMENT 'Agent唯一标识',
    `task_id`         BIGINT       NOT NULL COMMENT '关联schedule_task_shade.id',
    `user_id`         VARCHAR(64)  NOT NULL COMMENT '任务用户ID',
    `job_id`          VARCHAR(128) NOT NULL COMMENT '周期实例唯一ID',
    `application_id`  VARCHAR(128)          COMMENT '本次运行关联的Agent会话ID',
    `job_name`        VARCHAR(128) NOT NULL COMMENT '实例名称',
    `cyc_time`        VARCHAR(16)  NOT NULL COMMENT '计划执行时间，yyyyMMddHHmmss',
    `exec_start_time` DATETIME              COMMENT '实际开始时间',
    `exec_end_time`   DATETIME              COMMENT '实际结束时间',
    `status`          TINYINT      NOT NULL DEFAULT 0 COMMENT '实例状态',
    `is_deleted`      TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0否，1是',
    `create_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `modify_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_schedule_job_task_time` (`task_id`, `cyc_time`, `is_deleted`),
    KEY `idx_schedule_job_aid_time` (`aid`, `cyc_time`, `is_deleted`),
    KEY `idx_schedule_job_job_id` (`job_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'Agent周期任务实例';

CREATE TABLE IF NOT EXISTS `schedule_job_expand` (
    `id`              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `job_id`          VARCHAR(128) NOT NULL COMMENT '关联schedule_job.job_id',
    `user_id`         VARCHAR(64)  NOT NULL COMMENT '任务用户ID',
    `log_info`        TEXT                  COMMENT '运行日志或结果摘要',
    `exec_start_time` DATETIME              COMMENT '本次执行开始时间',
    `exec_end_time`   DATETIME              COMMENT '本次执行结束时间',
    `status`          TINYINT      NOT NULL DEFAULT 0 COMMENT '扩展执行状态',
    `is_deleted`      TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0否，1是',
    `create_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `modify_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_schedule_job_expand_job_id` (`job_id`, `is_deleted`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'Agent周期实例扩展日志';

CREATE TABLE IF NOT EXISTS `schedule_job_build_trigger` (
    `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `trigger_time` DATETIME     NOT NULL COMMENT '构建触发时间',
    `build_status` TINYINT      NOT NULL DEFAULT 0 COMMENT '构建状态：1构建中，2成功，3失败',
    `error_msg`    VARCHAR(500)          COMMENT '构建失败原因',
    `is_deleted`   TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0否，1是',
    `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `modify_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_schedule_build_trigger_time` (`trigger_time`, `build_status`, `is_deleted`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'Agent周期实例构建触发记录';

-- 2026.12.09：引入任务实例队列表，作为内存资源队列的溢出/提交DB记录，承载队列阶段流转与资源队列管控
CREATE TABLE IF NOT EXISTS `schedule_job_queue` (
    `id`                  BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `job_id`              VARCHAR(128) NOT NULL COMMENT '周期实例唯一ID，关联schedule_job.job_id（唯一关联键，与schedule_job_expand同口径）',
    `queue_resource_name` VARCHAR(64)  NOT NULL COMMENT '资源队列名：初步阶段统一为default；待租户/集群/组件概念引入后设计资源名映射',
    `task_id`             BIGINT       NOT NULL COMMENT '关联schedule_task_shade.id（冗余，任务级联清理用）',
    `aid`                 VARCHAR(64)  NOT NULL COMMENT 'Agent唯一标识（独立冗余列：级联删除/权限过滤；与queue_resource_name解耦，初步阶段无映射关系）',
    `stage`               TINYINT      NOT NULL DEFAULT 0 COMMENT '队列阶段：0=DB已落库，1=INQUEUE内存队列中，2=SUBMITTED已提交，3=NORESOURCE资源不足待重试',
    `retry_count`         INT          NOT NULL DEFAULT 0 COMMENT '入队失败重试次数',
    `next_retry_time`     DATETIME              COMMENT '下次允许入队重试时间（延迟重试调度用）',
    `is_deleted`          TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0否，1是',
    `create_time`         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `modify_time`         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_schedule_job_queue_job_id` (`job_id`),
    KEY `idx_schedule_job_queue_resource_stage` (`queue_resource_name`, `stage`, `is_deleted`),
    KEY `idx_schedule_job_queue_next_retry` (`stage`, `is_deleted`, `next_retry_time`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '任务实例队列（内存队列溢出/提交DB记录）';
