package cloud.changlu.agentforge.service.modules.plugins.local.dao;

import cloud.changlu.agentforge.service.modules.plugins.local.domain.pojo.LocalPluginCategoryPojo;

import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 本地插件分类 Mapper，对应 {@code ai_plugin_local_category} 表（SQL 种子维护，只读）。
 *
 * @author changlu
 * @since 2026-12-25
 */
@Mapper
public interface LocalPluginCategoryMapper {

    List<LocalPluginCategoryPojo> selectList();
}
