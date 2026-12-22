package cloud.changlu.agentforge.service.schedule.tool.exception;

/**
 * Schedule Tool 层的通用失败信号，不绑定任一宿主的异常类型。
 *
 * <p>消息前缀沿用既有约定：{@code INVALID_SCHEDULE:}、{@code SCHEDULE_CONFLICT:}、 {@code
 * TASK_NOT_FOUND:}、{@code RUN_NOT_FOUND:}。宿主自行决定如何映射为 HTTP 错误体。
 */
public class ScheduleToolException extends RuntimeException {

    public ScheduleToolException(String message) {
        super(message);
    }

    public ScheduleToolException(String message, Throwable cause) {
        super(message, cause);
    }
}
