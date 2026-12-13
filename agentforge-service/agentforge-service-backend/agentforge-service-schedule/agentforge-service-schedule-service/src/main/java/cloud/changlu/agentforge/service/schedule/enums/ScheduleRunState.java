package cloud.changlu.agentforge.service.schedule.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ScheduleRunState {
    SUCCESS(0, "任务执行成功"),
    MODEL_CALL_ERROR(1001, "模型调用异常"),
    CANCEL(1002, "任务已取消"),
    MAX_STEPS(1003, "执行步长达到上限"),
    UNKNOWN(1999, "未知任务状态");

    private final Integer code;
    private final String desc;

    public static ScheduleRunState getByCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (ScheduleRunState state : values()) {
            if (state.code.equals(code)) {
                return state;
            }
        }
        return null;
    }
}
