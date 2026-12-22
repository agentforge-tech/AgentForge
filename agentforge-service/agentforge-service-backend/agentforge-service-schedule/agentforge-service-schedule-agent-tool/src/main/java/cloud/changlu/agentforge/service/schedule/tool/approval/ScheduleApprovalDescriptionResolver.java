package cloud.changlu.agentforge.service.schedule.tool.approval;

import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescription;
import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescriptionContext;
import cloud.changlu.agentforge.service.schedule.tool.spi.ToolApprovalDescriptionFormatter;

import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 定时任务 Tool 审批描述解析器（JDK8）。
 *
 * <p>框架层 {@code InterruptRequest}/{@code AgentSuspendInfo} 不可变，且无审批描述 SPI；
 * 因此由宿主在「中断事件内容构建」处调用本解析器，把定时任务写操作的审批说明注入到审批卡。
 * 该类集中持有 {@code agent-tool} 模块注册的全部 {@link ToolApprovalDescriptionFormatter}，
 * 宿主无需逐个感知具体 Formatter。
 */
@Component
public class ScheduleApprovalDescriptionResolver {
    private final Map<String, ToolApprovalDescriptionFormatter> formatters;

    public ScheduleApprovalDescriptionResolver(
            List<ToolApprovalDescriptionFormatter> formatterList) {
        Map<String, ToolApprovalDescriptionFormatter> indexed =
                new LinkedHashMap<String, ToolApprovalDescriptionFormatter>();
        if (formatterList != null) {
            for (ToolApprovalDescriptionFormatter formatter : formatterList) {
                if (formatter != null && formatter.toolName() != null) {
                    indexed.put(formatter.toolName(), formatter);
                }
            }
        }
        this.formatters = Collections.unmodifiableMap(indexed);
    }

    /** 当前工具名是否有可用的审批描述器。 */
    public boolean supports(String toolName) {
        return toolName != null && formatters.containsKey(toolName);
    }

    /**
     * 解析审批描述；工具无匹配 Formatter 或描述构建失败时返回 null，宿主应回退到通用审批卡。
     */
    public ToolApprovalDescription resolve(
            String toolName,
            Long userId,
            String aid,
            Map<String, Object> arguments) {
        ToolApprovalDescriptionFormatter formatter = formatters.get(toolName);
        if (formatter == null) {
            return null;
        }
        try {
            return formatter.format(
                    ToolApprovalDescriptionContext.builder()
                            .toolName(toolName)
                            .userId(userId)
                            .aid(aid)
                            .arguments(arguments)
                            .build());
        } catch (RuntimeException e) {
            // 审批描述只是展示增强，失败时不能影响中断本身。
            return null;
        }
    }
}
