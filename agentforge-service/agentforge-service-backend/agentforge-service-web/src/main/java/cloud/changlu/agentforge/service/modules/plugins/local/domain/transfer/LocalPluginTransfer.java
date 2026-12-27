package cloud.changlu.agentforge.service.modules.plugins.local.domain.transfer;

import cloud.changlu.agentforge.service.modules.plugins.local.domain.pojo.LocalPluginCategoryPojo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.pojo.LocalPluginPojo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginCategoryVo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginConfigFieldVo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginToolVo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginVo;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 本地插件 JSON 字段（{@code tools / config_schema / default_config / plugin_config}） 与 VO 之间的转换。
 *
 * <p>JSON 字段由 SQL 种子预置，解析失败按空数据处理并记 WARN，避免单条脏数据阻断整个列表。
 *
 * @author changlu
 * @since 2026-12-25
 */
@Component
public class LocalPluginTransfer {

    private static final Logger LOGGER = LoggerFactory.getLogger(LocalPluginTransfer.class);

    private final ObjectMapper objectMapper;

    public LocalPluginTransfer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public LocalPluginCategoryVo toCategoryVo(LocalPluginCategoryPojo pojo) {
        LocalPluginCategoryVo vo = new LocalPluginCategoryVo();
        vo.setId(pojo.getId());
        vo.setName(pojo.getName());
        vo.setDescription(pojo.getDescription());
        vo.setIcon(pojo.getIcon());
        vo.setSortOrder(pojo.getSortOrder());
        return vo;
    }

    /** 定义 → 市场卡片（分类信息与实例数由调用方补充）。 */
    public LocalPluginVo toPluginVo(LocalPluginPojo pojo) {
        LocalPluginVo vo = new LocalPluginVo();
        vo.setId(pojo.getId());
        vo.setCode(pojo.getCode());
        vo.setName(pojo.getName());
        vo.setDescription(pojo.getDescription());
        vo.setIcon(pojo.getIcon());
        vo.setVersion(pojo.getVersion());
        vo.setCategoryId(pojo.getCategoryId());
        vo.setStatus(pojo.getStatus());
        vo.setSortOrder(pojo.getSortOrder());
        vo.setCreateTime(pojo.getCreateTime());
        vo.setModifyTime(pojo.getModifyTime());
        vo.setHasParam(hasParam(pojo));
        vo.setTools(parseTools(pojo.getTools()));
        vo.setConfigSchema(parseConfigSchema(pojo.getConfigSchema()));
        vo.setDefaultConfig(parseMap(pojo.getDefaultConfig()));
        return vo;
    }

    /** 定义表 {@code config_schema} 是否为 NULL / 空白：为 NULL 表示无参插件，安装即用。 */
    public boolean hasParam(LocalPluginPojo pojo) {
        return pojo.getConfigSchema() != null && !pojo.getConfigSchema().trim().isEmpty();
    }

    /** 解析定义表 {@code tools} JSON。 */
    public List<LocalPluginToolVo> parseTools(String toolsJson) {
        List<LocalPluginToolVo> tools =
                readJson(toolsJson, new TypeReference<List<LocalPluginToolVo>>() {});
        if (tools == null) {
            return new ArrayList<LocalPluginToolVo>();
        }
        for (LocalPluginToolVo tool : tools) {
            if (tool.getDefaultEnabled() == null) {
                tool.setDefaultEnabled(1);
            }
        }
        return tools;
    }

    /** 解析定义表 {@code config_schema} JSON。 */
    public List<LocalPluginConfigFieldVo> parseConfigSchema(String schemaJson) {
        List<LocalPluginConfigFieldVo> schema =
                readJson(schemaJson, new TypeReference<List<LocalPluginConfigFieldVo>>() {});
        return schema == null ? new ArrayList<LocalPluginConfigFieldVo>() : schema;
    }

    /** 解析 JSON 对象（{@code default_config / plugin_config}）。 */
    public Map<String, Object> parseMap(String json) {
        Map<String, Object> map = readJson(json, new TypeReference<Map<String, Object>>() {});
        return map == null
                ? new LinkedHashMap<String, Object>()
                : new LinkedHashMap<String, Object>(map);
    }

    /** 序列化 Map 为 JSON 字符串；空 Map 返回 null（表字段可为 NULL）。 */
    public String writeMap(Map<String, Object> map) {
        if (map == null || map.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(map);
        } catch (Exception e) {
            LOGGER.warn("[LOCAL-PLUGIN] json serialize failed, map={}", map, e);
            return null;
        }
    }

    private <T> T readJson(String json, TypeReference<T> type) {
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception e) {
            LOGGER.warn("[LOCAL-PLUGIN] json parse failed, json={}", json, e);
            return null;
        }
    }

    /** 空 Map 常量（用于无参插件传空配置）。 */
    public Map<String, Object> emptyMap() {
        return Collections.emptyMap();
    }
}
