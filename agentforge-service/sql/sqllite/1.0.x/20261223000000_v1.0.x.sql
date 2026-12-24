-- 2026.12.23：ai_model_config 新增 model_param 列（SQLite 版，TEXT 承载 JSON 字符串）。
-- 内容契约与 MySQL 版一致：{"maxInputKTokens":200,"maxOutputKTokens":8,"supportsImage":true}，
-- 为空表示按框架模型注册表推断；未知字段由消费端忽略，支持后续按 model_type 扩展。
ALTER TABLE ai_model_config
    ADD COLUMN model_param TEXT DEFAULT NULL;
