-- 2026.12.27：本地插件移除插件级工具开关（ai_plugin_local_install.tool_states）。
-- 工具管控统一收敛到 Agent 绑定层（agent_config.pluginConfig.localPlugins[].toolNames 勾选），
-- 插件页仅展示工具组清单，不再提供实例级开关。
-- SQLite 3.35+ 支持 DROP COLUMN；更旧版本需按“建新表→拷数据→删旧表→改名”四步重建。
ALTER TABLE ai_plugin_local_install DROP COLUMN tool_states;
