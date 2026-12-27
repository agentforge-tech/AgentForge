package cloud.changlu.agentforge.service.modules.plugins.local.service.impl;

import cloud.changlu.agentforge.service.common.pager.PageResult;
import cloud.changlu.agentforge.service.modules.agent.domain.config.LocalToolConfig;
import cloud.changlu.agentforge.service.modules.agent.domain.config.PluginConfig;
import cloud.changlu.agentforge.service.modules.agent.domain.config.StandardAgentConfig;
import cloud.changlu.agentforge.service.modules.plugins.local.dao.LocalPluginAgentRefMapper;
import cloud.changlu.agentforge.service.modules.plugins.local.dao.LocalPluginCategoryMapper;
import cloud.changlu.agentforge.service.modules.plugins.local.dao.LocalPluginInstallMapper;
import cloud.changlu.agentforge.service.modules.plugins.local.dao.LocalPluginMapper;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.pojo.LocalPluginCategoryPojo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.pojo.LocalPluginInstallPojo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.pojo.LocalPluginPojo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.req.LocalPluginConfigReq;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.req.LocalPluginInstallReq;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.req.LocalPluginQueryReq;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.transfer.LocalPluginTransfer;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginCategoryVo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginConfigFieldVo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginDetailVo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginInstanceVo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginToolVo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginVo;
import cloud.changlu.agentforge.service.modules.plugins.local.service.ILocalPluginService;
import cloud.changlu.agentforge.service.modules.plugins.local.support.LocalPluginInstanceFactory;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 本地插件（内置插件工具）业务实现。
 *
 * <p>两层模型：定义（{@code ai_plugin_local}，SQL 种子维护，全用户共享）→ 安装（{@code
 * ai_plugin_local_install}，用户创建的插件实例）。同一插件可创建多个实例，实例名称在同一插件下唯一。
 *
 * @author changlu
 * @since 2026-12-25
 */
@Service
public class LocalPluginServiceImpl implements ILocalPluginService {

    private static final Logger LOGGER = LoggerFactory.getLogger(LocalPluginServiceImpl.class);

    /** 当前用户（与 HTTP / MCP 插件模块一致，单用户部署模型） */
    private static final long DEFAULT_USER_ID = 1L;

    /** 实例名称最大长度 */
    private static final int INSTANCE_NAME_MAX_LENGTH = 128;

    /** 参数类型：1String 2Integer 3Number 4Boolean */
    private static final int DATA_TYPE_STRING = 1;

    private static final int DATA_TYPE_INTEGER = 2;
    private static final int DATA_TYPE_NUMBER = 3;
    private static final int DATA_TYPE_BOOLEAN = 4;

    /** 状态：0停用/不可用 1启用/可用 */
    private static final int STATUS_ENABLED = 1;

    private static final int STATUS_DISABLED = 0;

    private final LocalPluginMapper pluginMapper;
    private final LocalPluginInstallMapper installMapper;
    private final LocalPluginCategoryMapper categoryMapper;
    private final LocalPluginAgentRefMapper agentRefMapper;
    private final LocalPluginTransfer transfer;
    private final LocalPluginInstanceFactory instanceFactory;
    private final ObjectMapper objectMapper;

    public LocalPluginServiceImpl(
            LocalPluginMapper pluginMapper,
            LocalPluginInstallMapper installMapper,
            LocalPluginCategoryMapper categoryMapper,
            LocalPluginAgentRefMapper agentRefMapper,
            LocalPluginTransfer transfer,
            LocalPluginInstanceFactory instanceFactory,
            ObjectMapper objectMapper) {
        this.pluginMapper = pluginMapper;
        this.installMapper = installMapper;
        this.categoryMapper = categoryMapper;
        this.agentRefMapper = agentRefMapper;
        this.transfer = transfer;
        this.instanceFactory = instanceFactory;
        this.objectMapper = objectMapper;
    }

    // ------------------------------------------------------------------ 插件市场

    @Override
    public PageResult<List<LocalPluginVo>> pageMarket(LocalPluginQueryReq req) {
        LocalPluginQueryReq query = req == null ? new LocalPluginQueryReq() : req;
        List<LocalPluginPojo> pojos =
                pluginMapper.selectList(
                        query.getCategoryId(), trimToNull(query.getKeyword()), true);
        Map<Long, LocalPluginCategoryPojo> categoryMap = categoryMap();
        Map<Long, Integer> createdCountMap = createdCountMap();

        List<LocalPluginVo> rows = new ArrayList<LocalPluginVo>(pojos.size());
        for (LocalPluginPojo pojo : pojos) {
            LocalPluginVo vo = transfer.toPluginVo(pojo);
            LocalPluginCategoryPojo category =
                    pojo.getCategoryId() == null ? null : categoryMap.get(pojo.getCategoryId());
            if (category != null) {
                vo.setCategoryName(category.getName());
                vo.setCategoryIcon(category.getIcon());
            }
            Integer count = createdCountMap.get(pojo.getId());
            vo.setCreatedCount(count == null ? 0 : count);
            rows.add(vo);
        }
        return page(rows, query);
    }

    @Override
    public List<LocalPluginCategoryVo> listCategories() {
        List<LocalPluginCategoryPojo> pojos = categoryMapper.selectList();
        if (pojos == null || pojos.isEmpty()) {
            return Collections.emptyList();
        }
        List<LocalPluginCategoryVo> rows = new ArrayList<LocalPluginCategoryVo>(pojos.size());
        for (LocalPluginCategoryPojo pojo : pojos) {
            rows.add(transfer.toCategoryVo(pojo));
        }
        return rows;
    }

    // ------------------------------------------------------------------ 我的本地插件（实例）

    @Override
    public PageResult<List<LocalPluginInstanceVo>> pageInstances(LocalPluginQueryReq req) {
        LocalPluginQueryReq query = req == null ? new LocalPluginQueryReq() : req;
        List<LocalPluginInstallPojo> installs = installMapper.selectByUser(DEFAULT_USER_ID);
        if (installs == null || installs.isEmpty()) {
            return page(Collections.<LocalPluginInstanceVo>emptyList(), query);
        }
        Map<Long, LocalPluginPojo> pluginMap = pluginMap(installs);
        Map<Long, Integer> bindCountMap = agentBindCountMap(installs);

        String keyword = trimToNull(query.getKeyword());
        String lowerKeyword = keyword == null ? null : keyword.toLowerCase();
        List<LocalPluginInstanceVo> rows = new ArrayList<LocalPluginInstanceVo>(installs.size());
        for (LocalPluginInstallPojo install : installs) {
            LocalPluginPojo plugin = pluginMap.get(install.getPluginId());
            if (plugin == null) {
                LOGGER.warn(
                        "[LOCAL-PLUGIN] install {} references missing plugin {}",
                        install.getId(),
                        install.getPluginId());
                continue;
            }
            if (lowerKeyword != null && !matchesInstance(lowerKeyword, install, plugin)) {
                continue;
            }
            rows.add(toInstanceVo(install, plugin, bindCountMap));
        }
        return page(rows, query);
    }

    @Override
    public List<LocalPluginDetailVo> listBindableInstances() {
        List<LocalPluginInstallPojo> installs = installMapper.selectByUser(DEFAULT_USER_ID);
        if (installs == null || installs.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Long, LocalPluginPojo> pluginMap = pluginMap(installs);
        Map<Long, Integer> bindCountMap = agentBindCountMap(installs);
        List<LocalPluginDetailVo> rows = new ArrayList<LocalPluginDetailVo>(installs.size());
        for (LocalPluginInstallPojo install : installs) {
            if (!Integer.valueOf(STATUS_ENABLED).equals(install.getStatus())) {
                continue;
            }
            LocalPluginPojo plugin = pluginMap.get(install.getPluginId());
            if (plugin == null || !Integer.valueOf(STATUS_ENABLED).equals(plugin.getStatus())) {
                continue;
            }
            LocalPluginDetailVo vo = toDetailVo(install, plugin);
            Integer bindCount = bindCountMap.get(install.getId());
            vo.setAgentBindCount(bindCount == null ? 0 : bindCount);
            rows.add(vo);
        }
        return rows;
    }

    @Override
    public LocalPluginDetailVo detail(Long instanceId) {
        LocalPluginInstallPojo install = requireInstall(instanceId);
        LocalPluginPojo plugin = requirePlugin(install.getPluginId());
        return toDetailVo(install, plugin);
    }

    // ------------------------------------------------------------------ 安装 / 卸载

    @Override
    public LocalPluginDetailVo install(Long pluginId, LocalPluginInstallReq req) {
        LocalPluginPojo plugin = requirePlugin(pluginId);
        if (!Integer.valueOf(STATUS_ENABLED).equals(plugin.getStatus())) {
            throw new IllegalArgumentException("该本地插件已下架，无法安装");
        }
        LocalPluginInstallReq request = req == null ? new LocalPluginInstallReq() : req;

        String instanceName = trimToNull(request.getInstanceName());
        if (instanceName == null) {
            instanceName = defaultInstanceName(plugin);
        }
        validateInstanceName(instanceName);
        ensureInstanceNameUnique(plugin.getId(), instanceName, null);

        Map<String, Object> defaultConfig = transfer.parseMap(plugin.getDefaultConfig());
        Map<String, Object> pluginConfig;
        if (transfer.hasParam(plugin)) {
            Map<String, Object> submitted =
                    request.getPluginConfig() == null ? defaultConfig : request.getPluginConfig();
            pluginConfig = mergeAndValidateConfig(plugin, submitted);
        } else {
            pluginConfig = new LinkedHashMap<String, Object>();
        }

        Date now = new Date();
        LocalPluginInstallPojo pojo = new LocalPluginInstallPojo();
        pojo.setPluginId(plugin.getId());
        pojo.setInstanceName(instanceName);
        pojo.setCreateUserId(DEFAULT_USER_ID);
        pojo.setPluginConfig(transfer.writeMap(pluginConfig));
        pojo.setStatus(STATUS_ENABLED);
        pojo.setIsDeleted(0);
        pojo.setCreateTime(now);
        pojo.setModifyTime(now);
        installMapper.insert(pojo);
        return toDetailVo(pojo, plugin);
    }

    @Override
    public void uninstall(Long instanceId) {
        LocalPluginInstallPojo install = requireInstall(instanceId);
        Integer bindCount =
                agentBindCountMap(Collections.singletonList(install)).get(install.getId());
        if (bindCount != null && bindCount > 0) {
            throw new IllegalArgumentException("该插件实例已被 " + bindCount + " 个 Agent 绑定，请先解除绑定后再删除");
        }
        installMapper.deleteById(install.getId());
        instanceFactory.evict(install.getId());
    }

    // ------------------------------------------------------------------ 配置 / 启停

    @Override
    public LocalPluginDetailVo saveConfig(Long instanceId, LocalPluginConfigReq req) {
        LocalPluginInstallPojo install = requireInstall(instanceId);
        LocalPluginPojo plugin = requirePlugin(install.getPluginId());
        LocalPluginConfigReq request = req == null ? new LocalPluginConfigReq() : req;

        String instanceName = trimToNull(request.getInstanceName());
        if (instanceName != null) {
            validateInstanceName(instanceName);
            ensureInstanceNameUnique(install.getPluginId(), instanceName, install.getId());
            install.setInstanceName(instanceName);
        }

        if (transfer.hasParam(plugin)) {
            if (request.getPluginConfig() == null) {
                throw new IllegalArgumentException("该插件需要配置参数，pluginConfig 不能为空");
            }
            Map<String, Object> merged = mergeAndValidateConfig(plugin, request.getPluginConfig());
            install.setPluginConfig(transfer.writeMap(merged));
        } else if (request.getPluginConfig() != null && !request.getPluginConfig().isEmpty()) {
            // config_schema 为 NULL 的无参插件不提供配置能力
            throw new IllegalArgumentException("该插件无需配置参数，不支持保存配置");
        }

        install.setModifyTime(new Date());
        installMapper.update(install);
        instanceFactory.evict(install.getId());
        return toDetailVo(install, plugin);
    }

    @Override
    public LocalPluginDetailVo updateStatus(Long instanceId, Integer status) {
        LocalPluginInstallPojo install = requireInstall(instanceId);
        LocalPluginPojo plugin = requirePlugin(install.getPluginId());
        if (!Integer.valueOf(STATUS_ENABLED).equals(status)
                && !Integer.valueOf(STATUS_DISABLED).equals(status)) {
            throw new IllegalArgumentException("状态只能为 0（停用）或 1（启用）");
        }
        install.setStatus(status);
        install.setModifyTime(new Date());
        installMapper.update(install);
        instanceFactory.evict(install.getId());
        return toDetailVo(install, plugin);
    }

    // ------------------------------------------------------------------ 内部方法

    private LocalPluginDetailVo toDetailVo(LocalPluginInstallPojo install, LocalPluginPojo plugin) {
        LocalPluginDetailVo vo = new LocalPluginDetailVo();
        vo.setId(install.getId());
        vo.setPluginId(plugin.getId());
        vo.setCode(plugin.getCode());
        vo.setName(plugin.getName());
        vo.setDescription(plugin.getDescription());
        vo.setIcon(plugin.getIcon());
        vo.setVersion(plugin.getVersion());
        vo.setCategoryId(plugin.getCategoryId());
        vo.setInstanceName(install.getInstanceName());
        vo.setInstalled(true);
        vo.setStatus(install.getStatus());
        vo.setHasParam(transfer.hasParam(plugin));
        vo.setPluginConfig(transfer.parseMap(install.getPluginConfig()));
        vo.setDefaultConfig(transfer.parseMap(plugin.getDefaultConfig()));
        vo.setConfigSchema(transfer.parseConfigSchema(plugin.getConfigSchema()));
        vo.setTools(resolveTools(plugin));
        List<LocalPluginInstallPojo> single = Collections.singletonList(install);
        Integer bindCount = agentBindCountMap(single).get(install.getId());
        vo.setAgentBindCount(bindCount == null ? 0 : bindCount);
        return vo;
    }

    private LocalPluginInstanceVo toInstanceVo(
            LocalPluginInstallPojo install,
            LocalPluginPojo plugin,
            Map<Long, Integer> bindCountMap) {
        LocalPluginInstanceVo vo = new LocalPluginInstanceVo();
        vo.setId(install.getId());
        vo.setPluginId(plugin.getId());
        vo.setPluginCode(plugin.getCode());
        vo.setPluginName(plugin.getName());
        vo.setDescription(plugin.getDescription());
        vo.setIcon(plugin.getIcon());
        vo.setCategoryId(plugin.getCategoryId());
        vo.setInstanceName(install.getInstanceName());
        vo.setStatus(install.getStatus());
        vo.setHasParam(transfer.hasParam(plugin));
        List<LocalPluginToolVo> tools = resolveTools(plugin);
        vo.setToolCount(tools.size());
        Integer bindCount = bindCountMap.get(install.getId());
        vo.setAgentBindCount(bindCount == null ? 0 : bindCount);
        vo.setCreateTime(install.getCreateTime());
        vo.setModifyTime(install.getModifyTime());
        return vo;
    }

    /** 解析定义表工具组清单（工具是否可见由 {@code defaultEnabled} 表达，无实例级开关）。 */
    private List<LocalPluginToolVo> resolveTools(LocalPluginPojo plugin) {
        List<LocalPluginToolVo> tools = transfer.parseTools(plugin.getTools());
        for (LocalPluginToolVo tool : tools) {
            tool.setEnabled(
                    tool.getDefaultEnabled() == null ? STATUS_ENABLED : tool.getDefaultEnabled());
        }
        return tools;
    }

    /** 按 config_schema 校验安装参数：必填缺失、类型不符直接拒绝；未提交可选项回落 default_config。 */
    private Map<String, Object> mergeAndValidateConfig(
            LocalPluginPojo plugin, Map<String, Object> submitted) {
        List<LocalPluginConfigFieldVo> schema =
                transfer.parseConfigSchema(plugin.getConfigSchema());
        Map<String, Object> defaults = transfer.parseMap(plugin.getDefaultConfig());
        Map<String, Object> merged = new LinkedHashMap<String, Object>(defaults);
        Map<String, Object> input =
                submitted == null ? Collections.<String, Object>emptyMap() : submitted;

        for (LocalPluginConfigFieldVo field : schema) {
            String name = field.getName();
            Object raw = input.get(name);
            String value = raw == null ? null : String.valueOf(raw).trim();
            if (value == null || value.isEmpty()) {
                Object defaultValue = defaults.get(name);
                String defaultText =
                        defaultValue == null ? null : String.valueOf(defaultValue).trim();
                if (isRequired(field) && (defaultText == null || defaultText.isEmpty())) {
                    throw new IllegalArgumentException("「" + fieldLabel(field) + "」为必填项");
                }
                if (defaultValue != null) {
                    merged.put(name, defaultValue);
                } else {
                    merged.remove(name);
                }
                continue;
            }
            validateType(field, value);
            merged.put(name, raw);
        }
        return merged;
    }

    private void validateType(LocalPluginConfigFieldVo field, String value) {
        Integer dataType = field.getDataTypeValue();
        if (dataType == null) {
            return;
        }
        switch (dataType) {
            case DATA_TYPE_INTEGER:
                if (!value.matches("[-+]?\\d+")) {
                    throw new IllegalArgumentException("「" + fieldLabel(field) + "」必须为整数");
                }
                break;
            case DATA_TYPE_NUMBER:
                try {
                    new BigDecimal(value);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("「" + fieldLabel(field) + "」必须为数字");
                }
                break;
            case DATA_TYPE_BOOLEAN:
                if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
                    throw new IllegalArgumentException(
                            "「" + fieldLabel(field) + "」必须为 true 或 false");
                }
                break;
            case DATA_TYPE_STRING:
            default:
                break;
        }
    }

    private boolean isRequired(LocalPluginConfigFieldVo field) {
        return field.getRequired() != null && field.getRequired() == 1;
    }

    private String fieldLabel(LocalPluginConfigFieldVo field) {
        String label = trimToNull(field.getLabel());
        return label == null ? field.getName() : label;
    }

    private boolean matchesInstance(
            String lowerKeyword, LocalPluginInstallPojo install, LocalPluginPojo plugin) {
        return contains(lowerKeyword, install.getInstanceName())
                || contains(lowerKeyword, plugin.getName())
                || contains(lowerKeyword, plugin.getDescription());
    }

    private boolean contains(String lowerKeyword, String text) {
        return text != null && text.toLowerCase().contains(lowerKeyword);
    }

    private void validateInstanceName(String instanceName) {
        if (instanceName == null || instanceName.isEmpty()) {
            throw new IllegalArgumentException("实例名称不能为空");
        }
        if (instanceName.length() > INSTANCE_NAME_MAX_LENGTH) {
            throw new IllegalArgumentException("实例名称不能超过 " + INSTANCE_NAME_MAX_LENGTH + " 个字符");
        }
    }

    private void ensureInstanceNameUnique(Long pluginId, String instanceName, Long excludeId) {
        long count =
                installMapper.countByInstanceName(
                        pluginId, DEFAULT_USER_ID, instanceName, excludeId);
        if (count > 0) {
            throw new IllegalArgumentException("已存在同名插件实例：" + instanceName);
        }
    }

    /** 默认实例名称：{plugin.name}-{已有实例数+1}，重名时继续递增。 */
    private String defaultInstanceName(LocalPluginPojo plugin) {
        int existing = distinctInstanceNames(plugin.getId()).size();
        int seq = existing + 1;
        String candidate = plugin.getName() + "-" + seq;
        while (distinctInstanceNames(plugin.getId()).contains(candidate)) {
            seq++;
            candidate = plugin.getName() + "-" + seq;
        }
        return candidate;
    }

    private Set<String> distinctInstanceNames(Long pluginId) {
        List<LocalPluginInstallPojo> installs =
                installMapper.selectByPluginIdAndUser(pluginId, DEFAULT_USER_ID);
        Set<String> names = new HashSet<String>();
        if (installs != null) {
            for (LocalPluginInstallPojo install : installs) {
                if (install.getInstanceName() != null) {
                    names.add(install.getInstanceName());
                }
            }
        }
        return names;
    }

    private LocalPluginPojo requirePlugin(Long pluginId) {
        if (pluginId == null) {
            throw new IllegalArgumentException("插件ID不能为空");
        }
        LocalPluginPojo plugin = pluginMapper.selectById(pluginId);
        if (plugin == null) {
            throw new IllegalArgumentException("本地插件不存在或已下架：" + pluginId);
        }
        return plugin;
    }

    private LocalPluginInstallPojo requireInstall(Long instanceId) {
        if (instanceId == null) {
            throw new IllegalArgumentException("插件实例ID不能为空");
        }
        LocalPluginInstallPojo install = installMapper.selectById(instanceId);
        if (install == null) {
            throw new IllegalArgumentException("本地插件实例不存在或已删除：" + instanceId);
        }
        return install;
    }

    private Map<Long, LocalPluginCategoryPojo> categoryMap() {
        List<LocalPluginCategoryPojo> categories = categoryMapper.selectList();
        Map<Long, LocalPluginCategoryPojo> map = new HashMap<Long, LocalPluginCategoryPojo>();
        if (categories != null) {
            for (LocalPluginCategoryPojo category : categories) {
                map.put(category.getId(), category);
            }
        }
        return map;
    }

    private Map<Long, Integer> createdCountMap() {
        List<LocalPluginInstallPojo> installs = installMapper.selectByUser(DEFAULT_USER_ID);
        Map<Long, Integer> map = new HashMap<Long, Integer>();
        if (installs != null) {
            for (LocalPluginInstallPojo install : installs) {
                Long pluginId = install.getPluginId();
                Integer count = map.get(pluginId);
                map.put(pluginId, count == null ? 1 : count + 1);
            }
        }
        return map;
    }

    private Map<Long, LocalPluginPojo> pluginMap(List<LocalPluginInstallPojo> installs) {
        Set<Long> ids = new HashSet<Long>();
        for (LocalPluginInstallPojo install : installs) {
            if (install.getPluginId() != null) {
                ids.add(install.getPluginId());
            }
        }
        Map<Long, LocalPluginPojo> map = new HashMap<Long, LocalPluginPojo>();
        if (ids.isEmpty()) {
            return map;
        }
        List<LocalPluginPojo> plugins = pluginMapper.selectByIds(new ArrayList<Long>(ids));
        if (plugins != null) {
            for (LocalPluginPojo plugin : plugins) {
                map.put(plugin.getId(), plugin);
            }
        }
        return map;
    }

    /** 统计每个插件实例被多少 Agent 绑定（扫描 Agent 配置的 pluginConfig.localPlugins）。 */
    private Map<Long, Integer> agentBindCountMap(List<LocalPluginInstallPojo> installs) {
        Map<Long, Integer> counts = new HashMap<Long, Integer>();
        if (installs == null || installs.isEmpty()) {
            return counts;
        }
        Set<Long> instanceIds = new HashSet<Long>();
        for (LocalPluginInstallPojo install : installs) {
            if (install.getId() != null) {
                instanceIds.add(install.getId());
            }
        }
        List<String> agentConfigs = agentRefMapper.selectAgentConfigs(null);
        if (agentConfigs == null || agentConfigs.isEmpty()) {
            return counts;
        }
        Map<Long, Integer> byInstance = new HashMap<Long, Integer>();
        for (String agentConfig : agentConfigs) {
            if (agentConfig == null || !agentConfig.contains("localPlugins")) {
                continue;
            }
            for (Long instanceId : resolveBoundInstanceIds(agentConfig)) {
                if (instanceIds.contains(instanceId)) {
                    Integer count = byInstance.get(instanceId);
                    byInstance.put(instanceId, count == null ? 1 : count + 1);
                }
            }
        }
        counts.putAll(byInstance);
        return counts;
    }

    private Set<Long> resolveBoundInstanceIds(String agentConfigJson) {
        try {
            StandardAgentConfig config =
                    StandardAgentConfig.fromJson(agentConfigJson, objectMapper);
            if (config == null || config.getPluginConfig() == null) {
                return Collections.emptySet();
            }
            PluginConfig pluginConfig = config.getPluginConfig();
            if (pluginConfig.getLocalPlugins() == null) {
                return Collections.emptySet();
            }
            Set<Long> ids = new HashSet<Long>();
            for (LocalToolConfig toolConfig : pluginConfig.getLocalPlugins()) {
                if (toolConfig != null && toolConfig.getPluginId() != null) {
                    ids.add(toolConfig.getPluginId());
                }
            }
            return ids;
        } catch (Exception e) {
            LOGGER.warn("[LOCAL-PLUGIN] parse agent config failed when counting binds", e);
            return Collections.emptySet();
        }
    }

    private <T> PageResult<List<T>> page(List<T> rows, LocalPluginQueryReq query) {
        int pageNum = query.safePageNum();
        int pageSize = query.safePageSize();
        int total = rows.size();
        int fromIndex = (pageNum - 1) * pageSize;
        List<T> data;
        if (fromIndex >= total) {
            data = Collections.emptyList();
        } else {
            data = rows.subList(fromIndex, Math.min(fromIndex + pageSize, total));
        }
        return new PageResult<List<T>>(pageNum, pageSize, total, new ArrayList<T>(data));
    }

    private String trimToNull(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
