package cloud.changlu.agentforge.service.modules.plugins.local.controller;

import cloud.changlu.agentforge.service.common.pager.PageResult;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.req.LocalPluginConfigReq;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.req.LocalPluginInstallReq;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.req.LocalPluginQueryReq;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.req.LocalPluginStatusReq;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginCategoryVo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginDetailVo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginInstanceVo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginVo;
import cloud.changlu.agentforge.service.modules.plugins.local.service.ILocalPluginService;

import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 本地插件（内置插件工具）REST 接口。
 *
 * <p>路径对齐设计文档 5.2：{@code /api/plugin/local/**}。
 *
 * @author changlu
 * @since 2026-12-25
 */
@RestController
@RequestMapping("/api/plugin/local")
@CrossOrigin
public class LocalPluginController {

    private final ILocalPluginService service;

    public LocalPluginController(ILocalPluginService service) {
        this.service = service;
    }

    /** 插件市场：内置插件定义列表（分类 + 关键字 + 分页）。 */
    @GetMapping("/list")
    public PageResult<List<LocalPluginVo>> list(
            @RequestParam(value = "categoryId", required = false) Long categoryId,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "pageNum", required = false) Integer pageNum,
            @RequestParam(value = "pageSize", required = false) Integer pageSize) {
        LocalPluginQueryReq req = new LocalPluginQueryReq();
        req.setCategoryId(categoryId);
        req.setKeyword(keyword);
        req.setPageNum(pageNum);
        req.setPageSize(pageSize);
        return service.pageMarket(req);
    }

    /** 插件市场分类（ai_plugin_local_category 种子）。 */
    @GetMapping("/category/list")
    public List<LocalPluginCategoryVo> listCategories() {
        return service.listCategories();
    }

    /** 我的本地插件：插件实例列表（关键字 + 分页）。 */
    @GetMapping("/instance/page")
    public PageResult<List<LocalPluginInstanceVo>> pageInstances(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "pageNum", required = false) Integer pageNum,
            @RequestParam(value = "pageSize", required = false) Integer pageSize) {
        LocalPluginQueryReq req = new LocalPluginQueryReq();
        req.setKeyword(keyword);
        req.setPageNum(pageNum);
        req.setPageSize(pageSize);
        return service.pageInstances(req);
    }

    /** 可供 Agent 绑定的插件实例（启用中实例 + 当前开放工具）。 */
    @GetMapping("/instance/options")
    public List<LocalPluginDetailVo> listBindableInstances() {
        return service.listBindableInstances();
    }

    /** 插件实例详情：定义 + 工具组（含开关态）+ 参数声明 + 当前配置。 */
    @GetMapping("/{id}/detail")
    public LocalPluginDetailVo detail(@PathVariable("id") Long id) {
        return service.detail(id);
    }

    /** 安装：基于插件定义创建插件实例，plugin_config 按 default_config 初始化。 */
    @PostMapping("/{id}/install")
    public LocalPluginDetailVo install(
            @PathVariable("id") Long id, @RequestBody(required = false) LocalPluginInstallReq req) {
        return service.install(id, req);
    }

    /** 卸载：实例软删（定义保留，可重新创建）。 */
    @DeleteMapping("/{id}/uninstall")
    public void uninstall(@PathVariable("id") Long id) {
        service.uninstall(id);
    }

    /** 保存实例名称与安装参数（按 config_schema 校验），失效实例缓存。 */
    @PutMapping("/{id}/config")
    public LocalPluginDetailVo saveConfig(
            @PathVariable("id") Long id, @RequestBody LocalPluginConfigReq req) {
        return service.saveConfig(id, req);
    }

    /** 插件实例级启用/停用。 */
    @PutMapping("/{id}/status")
    public LocalPluginDetailVo updateStatus(
            @PathVariable("id") Long id, @RequestBody LocalPluginStatusReq req) {
        return service.updateStatus(id, req == null ? null : req.getStatus());
    }
}
