-- 2026.12.15：ai_agent_task_shade 取消 point_desc，统一用 task_conf 保存任务执行配置 JSON（{aid, pointDesc}）。
ALTER TABLE ai_agent_task_shade ADD COLUMN task_conf TEXT NOT NULL DEFAULT '{}';
UPDATE ai_agent_task_shade
   SET task_conf = json_object('aid', aid, 'pointDesc', COALESCE(point_desc, ''))
 WHERE task_conf = '{}' OR task_conf IS NULL OR task_conf = '';
ALTER TABLE ai_agent_task_shade DROP COLUMN point_desc;
