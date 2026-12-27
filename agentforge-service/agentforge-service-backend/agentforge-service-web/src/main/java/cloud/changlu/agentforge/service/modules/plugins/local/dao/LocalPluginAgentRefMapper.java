package cloud.changlu.agentforge.service.modules.plugins.local.dao;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 本地插件 Agent 绑定统计 Mapper：只读 {@code ai_agent_config.agent_config}，用于统计插件实例被多少 Agent 绑定。
 *
 * <p>绑定关系保存在 Agent 配置的 {@code pluginConfig.localPlugins} 里（见 {@code PluginConfig}），
 * 不在本地插件侧落关系表，故统计走一次只读扫描。
 *
 * @author changlu
 * @since 2026-12-25
 */
@Mapper
public interface LocalPluginAgentRefMapper {

    /** 查询未删除 Agent 的配置 JSON（{@code agent_config}）。 */
    List<String> selectAgentConfigs(@Param("createUserId") Long createUserId);
}
