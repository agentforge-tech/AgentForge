package cloud.changlu.agentforge.service.schedule.tool.domain.schedule;

import lombok.Data;

import java.util.List;

/**
 * 受控周期参数（内部 DTO）。
 *
 * <p>根据 {@code type} 使用对应字段：ONCE 使用 {@code dateTime}，DAILY 使用 {@code time}， WEEKLY 额外使用 {@code
 * weekdays}（1=周一，7=周日），MONTHLY 额外使用 {@code dayOfMonth}，CRON 使用 {@code cronExpression}。所有表达式均由
 * {@code ScheduleExpressionCompiler} 在服务端完成校验。
 *
 * <p>对模型暴露的 Tool 参数是扁平字段，由 {@code ScheduleManagementTool} 组装为本对象；
 * 该对象不再依赖任何三方注解，保持 JDK8 可编译。
 */
@Data
public class ScheduleSpec {
    /** Schedule type: ONCE, DAILY, WEEKLY, MONTHLY, or CRON. */
    private String type;

    /** ONCE: ISO-8601 local date-time, e.g. 2026-08-28T09:00:00. */
    private String dateTime;

    /** DAILY/WEEKLY/MONTHLY: local time HH:mm, e.g. 09:00. */
    private String time;

    /** WEEKLY: distinct integers 1..7, where 1 is Monday and 7 is Sunday. */
    private List<Integer> weekdays;

    /** MONTHLY: day of month 1..31. */
    private Integer dayOfMonth;

    /** CRON: Spring six-field cron expression; minimum interval 5 minutes. */
    private String cronExpression;
}
