package cloud.changlu.agentforge.service.modules.plugins.local.dao;

import cloud.changlu.agentforge.service.modules.plugins.local.domain.pojo.LocalPluginPojo;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 本地插件定义 Mapper，对应 {@code ai_plugin_local} 表。
 *
 * <p>定义由 SQL 种子维护（内置插件），服务层只读，不提供写入接口。
 *
 * @author changlu
 * @since 2026-12-25
 */
@Mapper
public interface LocalPluginMapper {

    LocalPluginPojo selectById(@Param("id") Long id);

    List<LocalPluginPojo> selectByIds(@Param("ids") List<Long> ids);

    /**
     * 插件市场列表（内置插件定义）。
     *
     * @param categoryId 分类ID，null 表示全部分类
     * @param keyword 关键字，模糊匹配 name / description
     * @param onlyAvailable 是否只看可安装（status = 1）
     */
    List<LocalPluginPojo> selectList(
            @Param("categoryId") Long categoryId,
            @Param("keyword") String keyword,
            @Param("onlyAvailable") boolean onlyAvailable);
}
