package cloud.changlu.agentforge.service.schedule.agent.tool.dto;

import dev.langchain4j.model.output.structured.Description;
import lombok.Data;

import java.util.List;

/**
 * 面向模型的受控周期参数。
 *
 * <p>根据 {@code type} 使用对应字段：ONCE 使用 {@code dateTime}，DAILY 使用 {@code time}， WEEKLY 额外使用 {@code
 * weekdays}（1=周一，7=周日），MONTHLY 额外使用 {@code dayOfMonth}，CRON 使用 {@code cronExpression}。所有表达式均由
 * {@code ScheduleExpressionCompiler} 在服务端完成校验。
 */
@Data
@Description(
        "A constrained schedule. ONCE requires dateTime; DAILY requires time; "
                + "WEEKLY requires time and weekdays; MONTHLY requires time and dayOfMonth; "
                + "CRON requires cronExpression. Do not mix fields belonging to different schedule types.")
public class ScheduleSpec {
    @Description(
            "Schedule type: ONCE, DAILY, WEEKLY, MONTHLY, or CRON. "
                    + "Use CRON only when the user explicitly provides or requests a custom cron expression.")
    private String type;

    @Description(
            "Execution date and time used only by ONCE, in ISO-8601 local date-time format, "
                    + "for example 2026-08-28T09:00:00")
    private String dateTime;

    @Description(
            "Local execution time used by DAILY, WEEKLY, or MONTHLY, in HH:mm format, for example 09:00")
    private String time;

    @Description(
            "Weekdays used only by WEEKLY; distinct integers from 1 to 7, where 1 is Monday and 7 is Sunday")
    private List<Integer> weekdays;

    @Description("Day of month used only by MONTHLY, from 1 to 31")
    private Integer dayOfMonth;

    @Description(
            "Custom Spring six-field cron expression used only by CRON, in second minute hour day-of-month month day-of-week order; "
                    + "for example '0 0 9 ? * MON-FRI'. Five-field Unix cron is not supported. Minimum interval is 5 minutes.")
    private String cronExpression;
}
