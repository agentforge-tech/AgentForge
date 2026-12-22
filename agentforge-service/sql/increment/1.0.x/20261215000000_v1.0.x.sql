-- 2026.12.15：ai_agent_task_shade 取消 point_desc，统一用 task_conf 保存任务执行配置 JSON（{aid, pointDesc}）。
USE `agentforge`;

ALTER TABLE `ai_agent_task_shade`
    ADD COLUMN `task_conf` JSON NULL COMMENT '任务执行配置JSON，task_type=1时为{aid,pointDesc}' AFTER `user_id`;

UPDATE `ai_agent_task_shade`
   SET `task_conf` = JSON_OBJECT('aid', `aid`, 'pointDesc', COALESCE(`point_desc`, ''))
 WHERE `task_conf` IS NULL;

ALTER TABLE `ai_agent_task_shade`
    MODIFY COLUMN `task_conf` JSON NOT NULL COMMENT '任务执行配置JSON，task_type=1时为{aid,pointDesc}';

ALTER TABLE `ai_agent_task_shade`
    DROP COLUMN `point_desc`;
