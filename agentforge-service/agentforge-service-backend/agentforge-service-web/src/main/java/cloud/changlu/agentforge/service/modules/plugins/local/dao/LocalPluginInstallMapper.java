package cloud.changlu.agentforge.service.modules.plugins.local.dao;

import cloud.changlu.agentforge.service.modules.plugins.local.domain.pojo.LocalPluginInstallPojo;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 本地插件用户安装（插件实例）Mapper，对应 {@code ai_plugin_local_install} 表。
 *
 * <p>表上无唯一键：同一插件允许同一用户创建多个实例（初始化配置不同），实例名称唯一性由服务层校验。
 *
 * @author changlu
 * @since 2026-12-25
 */
@Mapper
public interface LocalPluginInstallMapper {

    LocalPluginInstallPojo selectById(@Param("id") Long id);

    List<LocalPluginInstallPojo> selectByUser(@Param("createUserId") Long createUserId);

    List<LocalPluginInstallPojo> selectByPluginIdAndUser(
            @Param("pluginId") Long pluginId, @Param("createUserId") Long createUserId);

    long countByInstanceName(
            @Param("pluginId") Long pluginId,
            @Param("createUserId") Long createUserId,
            @Param("instanceName") String instanceName,
            @Param("excludeId") Long excludeId);

    int insert(LocalPluginInstallPojo pojo);

    int update(LocalPluginInstallPojo pojo);

    int updateStatus(@Param("id") Long id, @Param("status") Integer status);

    /** 逻辑删除（卸载）。 */
    int deleteById(@Param("id") Long id);
}
