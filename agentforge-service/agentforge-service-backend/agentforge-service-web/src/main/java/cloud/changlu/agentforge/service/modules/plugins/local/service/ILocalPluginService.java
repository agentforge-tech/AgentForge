package cloud.changlu.agentforge.service.modules.plugins.local.service;

import cloud.changlu.agentforge.service.common.pager.PageResult;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.req.LocalPluginConfigReq;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.req.LocalPluginInstallReq;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.req.LocalPluginQueryReq;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginCategoryVo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginDetailVo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginInstanceVo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginVo;

import java.util.List;

/**
 * 本地插件（内置插件工具）业务接口。
 *
 * @author changlu
 * @since 2026-12-25
 */
public interface ILocalPluginService {

    /** 插件市场：内置插件定义列表（分类 + 关键字 + 分页）。 */
    PageResult<List<LocalPluginVo>> pageMarket(LocalPluginQueryReq req);

    /** 插件市场分类（ai_plugin_local_category 种子）。 */
    List<LocalPluginCategoryVo> listCategories();

    /** 我的本地插件：用户创建的插件实例列表（关键字 + 分页）。 */
    PageResult<List<LocalPluginInstanceVo>> pageInstances(LocalPluginQueryReq req);

    /** 可供 Agent 绑定的插件实例（启用中的实例 + 当前开放工具），Agent 配置页选择器使用。 */
    List<LocalPluginDetailVo> listBindableInstances();

    /** 插件实例详情：定义 + 工具组（含开关态）+ 参数声明 + 当前配置。 */
    LocalPluginDetailVo detail(Long instanceId);

    /** 安装：创建插件实例，plugin_config 按 default_config 初始化。 */
    LocalPluginDetailVo install(Long pluginId, LocalPluginInstallReq req);

    /** 卸载：实例软删（定义保留，可重新创建）。 */
    void uninstall(Long instanceId);

    /** 保存实例名称与安装参数（按 config_schema 校验），失效实例缓存。 */
    LocalPluginDetailVo saveConfig(Long instanceId, LocalPluginConfigReq req);

    /** 插件实例级启用/停用。 */
    LocalPluginDetailVo updateStatus(Long instanceId, Integer status);
}
