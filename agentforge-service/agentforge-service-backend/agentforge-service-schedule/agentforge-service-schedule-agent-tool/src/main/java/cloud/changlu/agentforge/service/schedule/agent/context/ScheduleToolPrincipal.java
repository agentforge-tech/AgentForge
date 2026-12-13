package cloud.changlu.agentforge.service.schedule.agent.context;

import java.util.function.Supplier;

/**
 * 当前 Schedule Tool 调用绑定的可信主体。
 *
 * <p>用户身份来自服务端创建的 {@link ScheduleAgentToolContext}，不接受模型参数。 宿主负责把该主体落到自己的登录上下文（平台为 {@code
 * UserContextHolder}， 桌面为本地单用户），因此共享 Tool 层不再依赖任一宿主的线程上下文实现。
 */
@FunctionalInterface
public interface ScheduleToolPrincipal {

    /**
     * 以指定用户身份执行 action，并在结束后始终恢复执行线程原有主体。
     *
     * @param trustedUserId 服务端可信用户 ID，为空表示身份缺失
     * @param action 使用该身份访问领域 Service 的动作
     */
    <T> T call(Long trustedUserId, Supplier<T> action);
}
