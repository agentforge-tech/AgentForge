-- 2026.12.27：修复 OpenReach 内置插件定义 impl 旧类路径。
-- 早期种子 SQL 写入的是 cloud.changlu.agentforge.service.plugins.openreach.OpenReachLocalPluginProvider（缺少 provider 子包），
-- 已建库（INSERT IGNORE 不会更新既有行）会残留旧路径，导致 Agent 装配报「本地插件 impl 类不存在」。
-- 约定：内置插件 Provider 统一放在 cloud.changlu.agentforge.service.plugins.<code>.provider 子包，种子 SQL impl 指向该路径。
USE `agentforge`;

UPDATE `ai_plugin_local`
SET `impl` = 'cloud.changlu.agentforge.service.plugins.openreach.provider.OpenReachLocalPluginProvider'
WHERE `code` = 'openreach'
  AND `impl` = 'cloud.changlu.agentforge.service.plugins.openreach.OpenReachLocalPluginProvider';
