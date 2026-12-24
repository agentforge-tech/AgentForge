-- 2026.12.23：ai_model_config 新增 model_param 列，承载模型自定义参数 JSON
-- （{"maxInputKTokens":200,"maxOutputKTokens":8,"supportsImage":true}）。
-- 为空表示按框架模型注册表推断；未知字段由消费端忽略，支持后续按 model_type 扩展。
USE `agentforge`;

ALTER TABLE `ai_model_config`
    ADD COLUMN `model_param` VARCHAR(500) DEFAULT NULL
    COMMENT '模型参数JSON：{"maxInputKTokens":200,"maxOutputKTokens":8,"supportsImage":true}，为空按注册表推断'
    AFTER `api_key`;
