package cloud.changlu.agentforge.service.schedule.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 调度任务类型枚举。
 *
 * <p>决定 {@code schedule_task_shade.task_conf} 的 JSON 结构。当前仅支持 Agent 类型； 后续引入新类型时新增枚举值与对应 Runner 即可。
 */
@Getter
@AllArgsConstructor
public enum ScheduleTaskTypeEnum {

    /** Agent 对话任务：task_conf 为 {aid, pointDesc}。 */
    AGENT(1, "Agent任务");

    private final Integer code;
    private final String desc;

    public static ScheduleTaskTypeEnum getByCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (ScheduleTaskTypeEnum value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
