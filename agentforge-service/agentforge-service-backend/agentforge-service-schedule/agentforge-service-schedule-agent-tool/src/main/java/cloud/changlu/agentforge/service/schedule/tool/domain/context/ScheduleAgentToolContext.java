package cloud.changlu.agentforge.service.schedule.tool.domain.context;

import lombok.Builder;
import lombok.Value;

/**
 * 单个 Sandbox Agent 实例绑定的定时任务可信上下文。
 *
 * <p>该对象由服务端根据 Agent 初始化信息构建，而不是由模型通过 Tool 参数提交。 定时任务 Tool 因此只能操作这里绑定的 {@code
 * aid/userId}，避免模型伪造身份或跨 Agent 访问。对象创建后不可变，可安全地被当前 Agent 生命周期内的 Tool 共享。
 */
@Value
@Builder
public class ScheduleAgentToolContext {
    String aid;
    Long userId;
    @Builder.Default String timezone = "Asia/Shanghai";
    String conversationId;
    String channelId;
    @Builder.Default boolean scheduleEnabled = true;
}
